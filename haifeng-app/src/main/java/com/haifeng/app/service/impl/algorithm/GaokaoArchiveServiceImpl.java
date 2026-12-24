package com.haifeng.app.service.impl.algorithm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import com.haifeng.app.service.algorithm.GaokaoArchiveService;
import com.haifeng.app.vo.algorithm.*;
import com.haifeng.common.entity.algorithm.GaokaoBatch;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.algorithm.ScoreLine;
import com.haifeng.common.entity.algorithm.ScoreRank;
import com.haifeng.common.enums.GaokaoProfileEnums;
import com.haifeng.common.enums.ReformModelEnum;
import com.haifeng.common.enums.ScoreRankLookupStatus;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.GaokaoBatchMapper;
import com.haifeng.common.mapper.algorithm.MemberGaokaoMapper;
import com.haifeng.common.mapper.algorithm.ScoreLineMapper;
import com.haifeng.common.mapper.algorithm.ScoreRankMapper;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.util.SecurityUtil;
import com.haifeng.common.util.SnowflakeIdGenerator;
import com.haifeng.common.util.SubjectCategoryUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.Year;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class GaokaoArchiveServiceImpl implements GaokaoArchiveService {

    private final MemberGaokaoMapper memberGaokaoMapper;
    private final ProvinceReformService provinceReformService;
    private final ScoreRankMapper scoreRankMapper;
    private final GaokaoBatchMapper gaokaoBatchMapper;
    private final ScoreLineMapper scoreLineMapper;
    private final AdmissionGroupConfigService admissionGroupConfigService;

    // 3+3 选考科目池按省份读取（ProvinceReformService.getSubjectPool：默认六科，浙江七选三含技术）
    // 3+1+2 首选科目
    private static final List<String> SUBJECTS_FIRST_312 = Arrays.asList("物理", "历史");
    // 3+1+2 再选科目
    private static final List<String> SUBJECTS_SECOND_312 = Arrays.asList("化学", "生物", "政治", "地理");
    // 传统文理选项
    private static final List<String> SUBJECTS_TRADITIONAL = Arrays.asList("文科", "理科");
    /** 技术（浙江七选三） */
    private static final String TECHNOLOGY = "技术";

    /** 普通省份单科上限：语数外 150，选考科目 100（上海选考满分 70 也落在此范围内） */
    private static final int MAX_MAIN_SUBJECT = 150;
    private static final int MAX_ELECTIVE_SUBJECT = 100;
    /** 标准分省份（海南）单科标准分区间：Ti = 180 + 30×Zi ∈ [60, 300] */
    private static final int MIN_STANDARD_SUBJECT = 60;
    private static final int MAX_STANDARD_SUBJECT = 300;

    @Override
    public ReformModelVO getReformModel(String province, Integer year) {
        String reformModel = provinceReformService.getReformModel(province, year.shortValue());
        Map<String, List<String>> subjects = buildSubjectOptions(reformModel, province);

        return ReformModelVO.builder()
                .reformModel(reformModel)
                .subjects(subjects)
                .totalScore((int) provinceReformService.getTotalScore(province))
                .scoreStandardized(provinceReformService.isScoreStandardized(province))
                .build();
    }

    @Override
    public List<Integer> getAvailableYears() {
        int currentYear = Year.now().getValue();
        List<Integer> years = new ArrayList<>(5);
        for (int y = currentYear - 4; y <= currentYear; y++) {
            years.add(y);
        }
        return years;
    }

    @Override
    public ScoreRankVO getRank(String province, Integer year, String rawSubjectType,
                               Integer score, Integer policyBonus) {
        int bonus = policyBonus != null ? policyBonus : 0;
        int totalScore = score + bonus;
        validateTotalScore(province, totalScore, "投档总分");
        // 一分一段表按「含政策性照顾加分」的投档总分排序，不能用文化分直接查
        // 位次表按科类存储；前端传科类时原样使用，传首选科目原值（物理/化学…）时按改革模式转换
        String subjectType = toCategory(province, year, rawSubjectType);
        // 1. 先查当年数据
        ScoreRank rank = scoreRankMapper.selectOne(
                new LambdaQueryWrapper<ScoreRank>()
                        .eq(ScoreRank::getProvince, province)
                        .eq(ScoreRank::getYear, year.shortValue())
                        .eq(ScoreRank::getSubjectType, subjectType)
                        .eq(ScoreRank::getScore, (short) totalScore)
                        .eq(ScoreRank::getIsDeleted, false)
        );

        if (rank == null) {
            // 2. 显式区分「低于分段表最低段」与「该分数无对应行」，不能返回 0 或 null 静默兜底
            Integer minScore = scoreRankMapper.selectMinScore(province, year.shortValue(), subjectType);
            if (minScore != null && totalScore < minScore) {
                return ScoreRankVO.builder()
                        .totalScore(totalScore)
                        .lookupStatus(ScoreRankLookupStatus.OUT_OF_RANGE)
                        .message(ScoreRankLookupStatus.OUT_OF_RANGE.getMessage())
                        .build();
            }

            // 3. 当年无该分数行，回溯最近5年（仅查未删除记录），取最近一年
            List<ScoreRank> fallback = scoreRankMapper.selectList(
                    new LambdaQueryWrapper<ScoreRank>()
                            .eq(ScoreRank::getProvince, province)
                            .eq(ScoreRank::getSubjectType, subjectType)
                            .eq(ScoreRank::getScore, (short) totalScore)
                            .eq(ScoreRank::getIsDeleted, false)
                            .ge(ScoreRank::getYear, (short) (year - 5))
                            .lt(ScoreRank::getYear, year.shortValue())
                            .orderByDesc(ScoreRank::getYear)
                            .last("LIMIT 1")
            );
            if (fallback.isEmpty()) {
                return ScoreRankVO.builder()
                        .totalScore(totalScore)
                        .lookupStatus(ScoreRankLookupStatus.NOT_FOUND)
                        .message(ScoreRankLookupStatus.NOT_FOUND.getMessage())
                        .build();
            }

            rank = fallback.get(0);
            return ScoreRankVO.builder()
                    .totalScore(totalScore)
                    .lookupStatus(ScoreRankLookupStatus.FOUND)
                    .rank(rank.getRank())
                    .sameScoreCount(rank.getSameScoreCount())
                    .dataYear(rank.getYear().intValue())
                    .build();
        }

        return ScoreRankVO.builder()
                .totalScore(totalScore)
                .lookupStatus(ScoreRankLookupStatus.FOUND)
                .rank(rank.getRank())
                .sameScoreCount(rank.getSameScoreCount())
                .dataYear(year)
                .build();
    }

    @Override
    public BatchLineListVO getBatchLines(String province, Integer year, String rawSubjectType) {
        String subjectType = toCategory(province, year, rawSubjectType);
        // 1. 先查当年数据（批次字典关联分数线，均仅查未删除记录）
        List<BatchLineVO> batches = loadBatchLineVOs(province, year.shortValue(), subjectType);
        if (!batches.isEmpty()) {
            return BatchLineListVO.builder()
                    .dataYear(year)
                    .isCurrentYear(true)
                    .batches(batches)
                    .build();
        }

        // 2. 当年无数据，回退最近5年（必须限定 < 当年，避免脏的未来年份被当成"最新"）
        for (int back = 1; back <= 5; back++) {
            int dataYear = year - back;
            List<BatchLineVO> fallback = loadBatchLineVOs(province, (short) dataYear, subjectType);
            if (!fallback.isEmpty()) {
                return BatchLineListVO.builder()
                        .dataYear(dataYear)
                        .isCurrentYear(false)
                        .batches(fallback)
                        .build();
            }
        }

        return BatchLineListVO.builder()
                .dataYear(null)
                .isCurrentYear(false)
                .batches(Collections.emptyList())
                .build();
    }

    /**
     * 加载某省某年某科类的批次线列表：批次字典提供批次名称和资格线类型，分数线按资格线类型匹配。
     */
    private List<BatchLineVO> loadBatchLineVOs(String province, short year, String subjectType) {
        List<GaokaoBatch> batches = gaokaoBatchMapper.selectList(
                new LambdaQueryWrapper<GaokaoBatch>()
                        .eq(GaokaoBatch::getProvince, province)
                        .eq(GaokaoBatch::getYear, year)
                        .orderByAsc(GaokaoBatch::getBatchName)
        );
        if (batches == null || batches.isEmpty()) {
            return Collections.emptyList();
        }

        List<ScoreLine> lines = scoreLineMapper.selectList(
                new LambdaQueryWrapper<ScoreLine>()
                        .eq(ScoreLine::getProvince, province)
                        .eq(ScoreLine::getYear, year)
                        .eq(ScoreLine::getSubjectType, subjectType)
        );
        if (lines == null || lines.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, ScoreLine> lineByType = new HashMap<>();
        for (ScoreLine line : lines) {
            if (line.getLineType() != null) {
                lineByType.putIfAbsent(line.getLineType(), line);
            }
        }

        List<BatchLineVO> result = new ArrayList<>();
        for (GaokaoBatch batch : batches) {
            ScoreLine line = lineByType.get(batch.getEligibilityLineType());
            if (line == null || line.getScore() == null) {
                continue;
            }
            result.add(BatchLineVO.builder()
                    .batch(batch.getBatchName())
                    .scoreLine(line.getScore())
                    .rankLine(line.getRankLine())
                    .build());
        }
        return result;
    }

    @Override
    @Transactional
    public Long saveArchive(GaokaoArchiveSaveDTO dto) {
        Long memberId = SecurityUtil.getCurrentMemberId();
        short unifiedYear = admissionGroupConfigService.get().unifiedYear();

        MemberGaokao existing = memberGaokaoMapper.selectOne(
                new LambdaQueryWrapper<MemberGaokao>()
                        .eq(MemberGaokao::getMemberId, memberId)
        );

        if (existing == null) {
            // ===== 首次保存：省份以入参为准（此后不可再改） =====
            // 高考年份来自全局专业组配置，前端不传年份
            String reformModel = provinceReformService.getReformModel(
                    dto.getGaokaoProvince(), unifiedYear);
            validateSubjects(dto, reformModel, dto.getGaokaoProvince());
            validateScores(dto, dto.getGaokaoProvince());
            validateEnums(dto);

            MemberGaokao entity = convertToEntity(dto, unifiedYear);
            entity.setId(SnowflakeIdGenerator.nextId());
            entity.setMemberId(memberId);
            entity.setReformModel(reformModel);
            entity.setCreatedAt(OffsetDateTime.now());
            entity.setUpdatedAt(OffsetDateTime.now());
            if (dto.getScore() != null && dto.getBatchLineScore() != null) {
                entity.setScoreAboveLine(effectiveTotalScore(dto) - dto.getBatchLineScore());
            }
            memberGaokaoMapper.insert(entity);
            log.info("创建高考档案成功: memberId={}, archiveId={}", memberId, entity.getId());
            return entity.getId();
        } else {
            // ===== 已保存过档案：省份锁定，不可再改 =====
            // 省份直接决定选科体系、批次线、录取数据口径，故一经确认只允许改其它字段。
            if (StringUtils.hasText(dto.getGaokaoProvince())
                    && !dto.getGaokaoProvince().equals(existing.getGaokaoProvince())) {
                log.warn("拒绝修改已保存档案的省份: memberId={}, 入参={}, 库中={}",
                        memberId, dto.getGaokaoProvince(), existing.getGaokaoProvince());
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "高考省份保存后不可修改");
            }
            // ===== 选科锁定：科目一经保存即不可更改 =====
            // 选科直接决定科类归属、位次/批次线口径与专业组可见性，保存后再改会让已填志愿表口径失效。
            // 此处为服务端强制兜底：前端确认弹框 + 科目按钮置灰只是体验层，接口绕过必须拦住。
            if (StringUtils.hasText(existing.getSubjectType())
                    && (!Objects.equals(existing.getSubjectType(), dto.getSubjectType())
                    || !Objects.equals(existing.getSecondSubjectType(), dto.getSecondSubjectType())
                    || !Objects.equals(existing.getThirdSubjectType(), dto.getThirdSubjectType()))) {
                log.warn("拒绝修改已保存档案的选科: memberId={}, 库中={}/{}/{}, 入参={}/{}/{}",
                        memberId,
                        existing.getSubjectType(), existing.getSecondSubjectType(), existing.getThirdSubjectType(),
                        dto.getSubjectType(), dto.getSecondSubjectType(), dto.getThirdSubjectType());
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "选科已确认，保存后不可更改");
            }
            // 改革模式按「库中省份」和本次配置年份推导，避免入参省份为空时误判
            String reformModel = provinceReformService.getReformModel(
                    existing.getGaokaoProvince(), unifiedYear);
            validateSubjects(dto, reformModel, existing.getGaokaoProvince());
            validateScores(dto, existing.getGaokaoProvince());
            validateEnums(dto);

            updateExistingFromDto(existing, dto, reformModel, unifiedYear);
            existing.setUpdatedAt(OffsetDateTime.now());
            memberGaokaoMapper.updateById(existing);
            log.info("更新高考档案成功: memberId={}, archiveId={}", memberId, existing.getId());
            return existing.getId();
        }
    }

    @Override
    public GaokaoArchiveVO getMyArchive() {
        Long memberId = SecurityUtil.getCurrentMemberId();

        MemberGaokao archive = memberGaokaoMapper.selectOne(
                new LambdaQueryWrapper<MemberGaokao>()
                        .eq(MemberGaokao::getMemberId, memberId)
        );

        if (archive == null) {
            log.info("用户高考档案不存在: memberId={}", memberId);
            return null;
        }

        return convertToVO(archive);
    }

    // ==================== 私有方法 ====================

    /** 首选科目 → 科类（已是科类口径时原样返回；无法识别时保留原值，查不到即返回空，不改变旧行为）。 */
    private String toCategory(String province, Integer year, String subjectType) {
        String reformModel = year == null ? null : provinceReformService.getReformModel(province, year.shortValue());
        String category = SubjectCategoryUtil.resolve(reformModel, subjectType);
        return category != null ? category : subjectType;
    }

    /**
     * 构建可选科目选项
     */
    private Map<String, List<String>> buildSubjectOptions(String reformModel, String province) {
        Map<String, List<String>> subjects = new LinkedHashMap<>();

        if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel)) {
            // 3+3: 按省份科目池选3（默认六科，浙江七选三含技术）
            subjects.put("first", new ArrayList<>(provinceReformService.getSubjectPool(province)));
        } else if (ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(reformModel)) {
            // 3+1+2: 首选2选1，再选4选2
            subjects.put("first", new ArrayList<>(SUBJECTS_FIRST_312));
            subjects.put("second", new ArrayList<>(SUBJECTS_SECOND_312));
        } else {
            // 传统文理
            subjects.put("first", new ArrayList<>(SUBJECTS_TRADITIONAL));
        }

        return subjects;
    }

    /**
     * 校验科目是否符合改革模式的合法选项
     */
    private void validateSubjects(GaokaoArchiveSaveDTO dto, String reformModel, String province) {
        if (ReformModelEnum.TRADITIONAL.getValue().equals(reformModel)) {
            if (!SUBJECTS_TRADITIONAL.contains(dto.getSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "传统文理模式下科目只能是文科或理科");
            }
            return;
        }

        if (ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(reformModel)) {
            if (!SUBJECTS_FIRST_312.contains(dto.getSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "3+1+2模式首选科目只能是物理或历史");
            }
            if (dto.getSecondSubjectType() != null && !SUBJECTS_SECOND_312.contains(dto.getSecondSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "3+1+2模式再选科目只能是化学、生物、政治、地理");
            }
            if (dto.getThirdSubjectType() != null && !SUBJECTS_SECOND_312.contains(dto.getThirdSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "3+1+2模式再选科目只能是化学、生物、政治、地理");
            }
            return;
        }

        if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel)) {
            List<String> pool = provinceReformService.getSubjectPool(province);
            String message = "3+3模式选考科目只能是" + String.join("、", pool);
            if (!pool.contains(dto.getSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), message);
            }
            if (dto.getSecondSubjectType() != null && !pool.contains(dto.getSecondSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), message);
            }
            if (dto.getThirdSubjectType() != null && !pool.contains(dto.getThirdSubjectType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), message);
            }
        }
    }

    /**
     * 按省份校验分数范围（DTO 注解只做宽松兜底）：
     * <ul>
     *   <li>总分、批次省控线 ≤ 该省满分（海南 900 / 上海 660 / 默认 750）；</li>
     *   <li>标准分省份（海南）单科 60–300；其余省份语数外 0–150、选考 0–100；</li>
     *   <li>技术成绩只允许科目池含「技术」的省份（浙江）填写。</li>
     * </ul>
     */
    private void validateScores(GaokaoArchiveSaveDTO dto, String province) {
        validateTotalScore(province, dto.getScore(), "高考文化总分");
        validateTotalScore(province, dto.getBatchLineScore(), "批次省控线");
        if (dto.getPolicyBonus() != null && (dto.getPolicyBonus() < 0 || dto.getPolicyBonus() > 50)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "政策加分须在0-50之间");
        }
        // 一分一段表按含加分总分口径，投档总分同样不能超过该省满分
        validateTotalScore(province, effectiveTotalScore(dto), "投档总分");

        if (dto.getScoreTechnology() != null && !provinceReformService.getSubjectPool(province).contains(TECHNOLOGY)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), province + "选考科目不含技术，不能填写技术成绩");
        }

        boolean standardized = provinceReformService.isScoreStandardized(province);
        int mainMin = standardized ? MIN_STANDARD_SUBJECT : 0;
        int mainMax = standardized ? MAX_STANDARD_SUBJECT : MAX_MAIN_SUBJECT;
        int electiveMin = standardized ? MIN_STANDARD_SUBJECT : 0;
        int electiveMax = standardized ? MAX_STANDARD_SUBJECT : MAX_ELECTIVE_SUBJECT;
        String hint = standardized ? "（标准分）" : "";

        checkRange("语文成绩" + hint, dto.getScoreChinese(), mainMin, mainMax);
        checkRange("数学成绩" + hint, dto.getScoreMath(), mainMin, mainMax);
        checkRange("外语成绩" + hint, dto.getScoreForeignLanguage(), mainMin, mainMax);
        checkRange("物理分数" + hint, dto.getScorePhysics(), electiveMin, electiveMax);
        checkRange("化学分数" + hint, dto.getScoreChemistry(), electiveMin, electiveMax);
        checkRange("生物分数" + hint, dto.getScoreBiology(), electiveMin, electiveMax);
        checkRange("政治分数" + hint, dto.getScorePolitics(), electiveMin, electiveMax);
        checkRange("历史分数" + hint, dto.getScoreHistory(), electiveMin, electiveMax);
        checkRange("地理分数" + hint, dto.getScoreGeography(), electiveMin, electiveMax);
        checkRange("技术分数" + hint, dto.getScoreTechnology(), electiveMin, electiveMax);
    }

    /** 校验所有受控取值字段（与 DB CHECK 约束、GaokaoProfileEnums 保持一致） */
    private void validateEnums(GaokaoArchiveSaveDTO dto) {
        GaokaoProfileEnums.validate("vision_type", dto.getVisionType());
        GaokaoProfileEnums.validate("oral_exam_level", dto.getOralExamLevel());
        GaokaoProfileEnums.validate("hearing", dto.getHearing());
        GaokaoProfileEnums.validate("infectious_disease", dto.getInfectiousDisease());
        GaokaoProfileEnums.validate("marital_status", dto.getMaritalStatus());
        GaokaoProfileEnums.validate("ethnicity", dto.getEthnicity());
        GaokaoProfileEnums.validate("political_status", dto.getPoliticalStatus());
        GaokaoProfileEnums.validate("household_type", dto.getHouseholdType());
        GaokaoProfileEnums.validate("special_plan_signup_status", dto.getSpecialPlanSignupStatus());
        GaokaoProfileEnums.validate("rank_source", dto.getRankSource());
        GaokaoProfileEnums.validate("political_review_status", dto.getPoliticalReviewStatus());
    }

    /** 投档总分 = 文化总分 + 政策性照顾加分（缺失按 0 处理） */
    private int effectiveTotalScore(GaokaoArchiveSaveDTO dto) {
        return dto.getScore() + (dto.getPolicyBonus() != null ? dto.getPolicyBonus() : 0);
    }

    /** 总分类分数不能超过该省满分 */
    private void validateTotalScore(String province, Integer score, String label) {
        if (score == null) {
            return;
        }
        short totalScore = provinceReformService.getTotalScore(province);
        if (score > totalScore) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    label + "不能大于" + totalScore + "（" + province + "满分" + totalScore + "）");
        }
    }

    private static void checkRange(String label, Integer value, int min, int max) {
        if (value != null && (value < min || value > max)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    label + "须在" + min + "-" + max + "之间");
        }
    }

    /**
     * DTO 转 Entity（仅用于新增）
     */
    private MemberGaokao convertToEntity(GaokaoArchiveSaveDTO dto, short unifiedYear) {
        return MemberGaokao.builder()
                .gaokaoYear(unifiedYear)
                .gaokaoProvince(dto.getGaokaoProvince())
                .score(dto.getScore())
                .policyBonus(dto.getPolicyBonus())
                .rank(dto.getRank())
                .rankSource(dto.getRankSource())
                .subjectType(dto.getSubjectType())
                .secondSubjectType(dto.getSecondSubjectType())
                .thirdSubjectType(dto.getThirdSubjectType())
                .scoreChinese(dto.getScoreChinese())
                .scoreMath(dto.getScoreMath())
                .scoreForeignLanguage(dto.getScoreForeignLanguage())
                .scorePhysics(dto.getScorePhysics())
                .scoreChemistry(dto.getScoreChemistry())
                .scoreBiology(dto.getScoreBiology())
                .scorePolitics(dto.getScorePolitics())
                .scoreHistory(dto.getScoreHistory())
                .scoreGeography(dto.getScoreGeography())
                .scoreTechnology(dto.getScoreTechnology())
                .foreignLanguage(dto.getForeignLanguage())
                .oralExamLevel(dto.getOralExamLevel())
                .visionType(dto.getVisionType())
                .isColorBlind(dto.getIsColorBlind())
                .isColorWeak(dto.getIsColorWeak())
                .isSingleColorRecognizable(dto.getIsSingleColorRecognizable())
                .visionLeft(dto.getVisionLeft())
                .visionRight(dto.getVisionRight())
                .hasSmellDisorder(dto.getHasSmellDisorder())
                .hearing(dto.getHearing())
                .infectiousDisease(dto.getInfectiousDisease())
                .heightCm(dto.getHeightCm())
                .weightKg(dto.getWeightKg())
                .isLeftHanded(dto.getIsLeftHanded())
                .hasTattoo(dto.getHasTattoo())
                .hasScar(dto.getHasScar())
                .hasStutter(dto.getHasStutter())
                .fitness50m(dto.getFitness50m())
                .fitnessLongJump(dto.getFitnessLongJump())
                .fitness1000m(dto.getFitness1000m())
                .fitnessPullup(dto.getFitnessPullup())
                .isFreshGraduate(dto.getIsFreshGraduate())
                .ethnicity(dto.getEthnicity())
                .birthDate(dto.getBirthDate())
                .maritalStatus(dto.getMaritalStatus())
                .politicalStatus(dto.getPoliticalStatus())
                .householdType(dto.getHouseholdType())
                .isPovertyCounty(dto.getIsPovertyCounty())
                .householdCountyCode(dto.getHouseholdCountyCode())
                .schoolCountyCode(dto.getSchoolCountyCode())
                .localStudyYears(dto.getLocalStudyYears())
                .guardianHouseholdSame(dto.getGuardianHouseholdSame())
                .specialPlanSignupStatus(dto.getSpecialPlanSignupStatus())
                .batch(dto.getBatch())
                .batchDataYear(dto.getBatchDataYear())
                .batchLineScore(dto.getBatchLineScore())
                .gender(dto.getGender())
                .otherHealthConditions(dto.getOtherHealthConditions())
                .politicalReviewStatus(dto.getPoliticalReviewStatus())
                .personalityTraits(dto.getPersonalityTraits())
                .acceptGrassroot(dto.getAcceptGrassroot())
                .acceptShiftWork(dto.getAcceptShiftWork())
                .acceptNightWork(dto.getAcceptNightWork())
                .acceptBusinessTrip(dto.getAcceptBusinessTrip())
                .acceptRelocation(dto.getAcceptRelocation())
                .interestDirection(dto.getInterestDirection())
                .rejectedIndustries(dto.getRejectedIndustries())
                .tuitionAffordability(dto.getTuitionAffordability())
                .stayInProvince(dto.getStayInProvince())
                .familyResources(dto.getFamilyResources())
                .careerDevPath(dto.getCareerDevPath())
                .rejectedDirections(dto.getRejectedDirection())
                .intendedMajor(dto.getIntendedMajor())
                .targetCity(dto.getTargetCity())
                .budgetTotal(dto.getBudgetTotal())
                .acceptAbroad(dto.getAcceptAbroad())
                .build();
    }

    /**
     * 更新已有档案：将 DTO 字段设置到 existing 实体。
     * ⚠️ 省份不在此覆盖：省份一经保存即锁定，始终沿用库中值（saveArchive 已做校验拦截）。
     */
    private void updateExistingFromDto(MemberGaokao existing, GaokaoArchiveSaveDTO dto, String reformModel,
                                       short unifiedYear) {
        existing.setGaokaoYear(unifiedYear);
        existing.setScore(dto.getScore());
        existing.setPolicyBonus(dto.getPolicyBonus());
        existing.setRank(dto.getRank());
        existing.setRankSource(dto.getRankSource());
        existing.setReformModel(reformModel);
        existing.setSubjectType(dto.getSubjectType());
        existing.setSecondSubjectType(dto.getSecondSubjectType());
        existing.setThirdSubjectType(dto.getThirdSubjectType());
        existing.setScoreChinese(dto.getScoreChinese());
        existing.setScoreMath(dto.getScoreMath());
        existing.setScoreForeignLanguage(dto.getScoreForeignLanguage());
        existing.setScorePhysics(dto.getScorePhysics());
        existing.setScoreChemistry(dto.getScoreChemistry());
        existing.setScoreBiology(dto.getScoreBiology());
        existing.setScorePolitics(dto.getScorePolitics());
        existing.setScoreHistory(dto.getScoreHistory());
        existing.setScoreGeography(dto.getScoreGeography());
        existing.setScoreTechnology(dto.getScoreTechnology());
        existing.setForeignLanguage(dto.getForeignLanguage());
        existing.setOralExamLevel(dto.getOralExamLevel());
        existing.setVisionType(dto.getVisionType());
        existing.setIsColorBlind(dto.getIsColorBlind());
        existing.setIsColorWeak(dto.getIsColorWeak());
        existing.setIsSingleColorRecognizable(dto.getIsSingleColorRecognizable());
        existing.setVisionLeft(dto.getVisionLeft());
        existing.setVisionRight(dto.getVisionRight());
        existing.setHasSmellDisorder(dto.getHasSmellDisorder());
        existing.setHearing(dto.getHearing());
        existing.setInfectiousDisease(dto.getInfectiousDisease());
        existing.setHeightCm(dto.getHeightCm());
        existing.setWeightKg(dto.getWeightKg());
        existing.setIsLeftHanded(dto.getIsLeftHanded());
        existing.setHasTattoo(dto.getHasTattoo());
        existing.setHasScar(dto.getHasScar());
        existing.setHasStutter(dto.getHasStutter());
        existing.setFitness50m(dto.getFitness50m());
        existing.setFitnessLongJump(dto.getFitnessLongJump());
        existing.setFitness1000m(dto.getFitness1000m());
        existing.setFitnessPullup(dto.getFitnessPullup());
        existing.setIsFreshGraduate(dto.getIsFreshGraduate());
        existing.setEthnicity(dto.getEthnicity());
        existing.setBirthDate(dto.getBirthDate());
        existing.setMaritalStatus(dto.getMaritalStatus());
        existing.setPoliticalStatus(dto.getPoliticalStatus());
        existing.setHouseholdType(dto.getHouseholdType());
        existing.setIsPovertyCounty(dto.getIsPovertyCounty());
        existing.setHouseholdCountyCode(dto.getHouseholdCountyCode());
        existing.setSchoolCountyCode(dto.getSchoolCountyCode());
        existing.setLocalStudyYears(dto.getLocalStudyYears());
        existing.setGuardianHouseholdSame(dto.getGuardianHouseholdSame());
        existing.setSpecialPlanSignupStatus(dto.getSpecialPlanSignupStatus());
        existing.setBatch(dto.getBatch());
        existing.setBatchDataYear(dto.getBatchDataYear());
        existing.setBatchLineScore(dto.getBatchLineScore());
        existing.setGender(dto.getGender());
        existing.setOtherHealthConditions(dto.getOtherHealthConditions());
        existing.setPoliticalReviewStatus(dto.getPoliticalReviewStatus());
        existing.setPersonalityTraits(dto.getPersonalityTraits());
        existing.setAcceptGrassroot(dto.getAcceptGrassroot());
        existing.setAcceptShiftWork(dto.getAcceptShiftWork());
        existing.setAcceptNightWork(dto.getAcceptNightWork());
        existing.setAcceptBusinessTrip(dto.getAcceptBusinessTrip());
        existing.setAcceptRelocation(dto.getAcceptRelocation());
        existing.setInterestDirection(dto.getInterestDirection());
        existing.setRejectedIndustries(dto.getRejectedIndustries());
        existing.setTuitionAffordability(dto.getTuitionAffordability());
        existing.setStayInProvince(dto.getStayInProvince());
        existing.setFamilyResources(dto.getFamilyResources());
        existing.setCareerDevPath(dto.getCareerDevPath());
        existing.setRejectedDirections(dto.getRejectedDirection());
        existing.setIntendedMajor(dto.getIntendedMajor());
        existing.setTargetCity(dto.getTargetCity());
        existing.setBudgetTotal(dto.getBudgetTotal());
        existing.setAcceptAbroad(dto.getAcceptAbroad());
        if (dto.getScore() != null && dto.getBatchLineScore() != null) {
            existing.setScoreAboveLine(effectiveTotalScore(dto) - dto.getBatchLineScore());
        }
    }

    /**
     * Entity 转 VO
     */
    private GaokaoArchiveVO convertToVO(MemberGaokao entity) {
        return GaokaoArchiveVO.builder()
                .id(entity.getId())
                .gaokaoYear(entity.getGaokaoYear())
                .gaokaoProvince(entity.getGaokaoProvince())
                .score(entity.getScore())
                .policyBonus(entity.getPolicyBonus())
                .rank(entity.getRank())
                .rankSource(entity.getRankSource())
                .reformModel(entity.getReformModel())
                .subjectType(entity.getSubjectType())
                .secondSubjectType(entity.getSecondSubjectType())
                .thirdSubjectType(entity.getThirdSubjectType())
                .scoreChinese(entity.getScoreChinese())
                .scoreMath(entity.getScoreMath())
                .scoreForeignLanguage(entity.getScoreForeignLanguage())
                .scorePhysics(entity.getScorePhysics())
                .scoreChemistry(entity.getScoreChemistry())
                .scoreBiology(entity.getScoreBiology())
                .scorePolitics(entity.getScorePolitics())
                .scoreHistory(entity.getScoreHistory())
                .scoreGeography(entity.getScoreGeography())
                .scoreTechnology(entity.getScoreTechnology())
                .foreignLanguage(entity.getForeignLanguage())
                .oralExamLevel(entity.getOralExamLevel())
                .visionType(entity.getVisionType())
                .isColorBlind(entity.getIsColorBlind())
                .isColorWeak(entity.getIsColorWeak())
                .isSingleColorRecognizable(entity.getIsSingleColorRecognizable())
                .visionLeft(entity.getVisionLeft())
                .visionRight(entity.getVisionRight())
                .hasSmellDisorder(entity.getHasSmellDisorder())
                .hearing(entity.getHearing())
                .infectiousDisease(entity.getInfectiousDisease())
                .heightCm(entity.getHeightCm())
                .weightKg(entity.getWeightKg())
                .isLeftHanded(entity.getIsLeftHanded())
                .hasTattoo(entity.getHasTattoo())
                .hasScar(entity.getHasScar())
                .hasStutter(entity.getHasStutter())
                .fitness50m(entity.getFitness50m())
                .fitnessLongJump(entity.getFitnessLongJump())
                .fitness1000m(entity.getFitness1000m())
                .fitnessPullup(entity.getFitnessPullup())
                .isFreshGraduate(entity.getIsFreshGraduate())
                .ethnicity(entity.getEthnicity())
                .birthDate(entity.getBirthDate())
                .maritalStatus(entity.getMaritalStatus())
                .politicalStatus(entity.getPoliticalStatus())
                .householdType(entity.getHouseholdType())
                .isPovertyCounty(entity.getIsPovertyCounty())
                .householdCountyCode(entity.getHouseholdCountyCode())
                .schoolCountyCode(entity.getSchoolCountyCode())
                .localStudyYears(entity.getLocalStudyYears())
                .guardianHouseholdSame(entity.getGuardianHouseholdSame())
                .specialPlanSignupStatus(entity.getSpecialPlanSignupStatus())
                .batch(entity.getBatch())
                .batchDataYear(entity.getBatchDataYear())
                .batchLineScore(entity.getBatchLineScore())
                .scoreAboveLine(entity.getScoreAboveLine())
                .gender(entity.getGender())
                .otherHealthConditions(entity.getOtherHealthConditions())
                .politicalReviewStatus(entity.getPoliticalReviewStatus())
                .personalityTraits(entity.getPersonalityTraits())
                .acceptGrassroot(entity.getAcceptGrassroot())
                .acceptShiftWork(entity.getAcceptShiftWork())
                .acceptNightWork(entity.getAcceptNightWork())
                .acceptBusinessTrip(entity.getAcceptBusinessTrip())
                .acceptRelocation(entity.getAcceptRelocation())
                .interestDirection(entity.getInterestDirection())
                .rejectedIndustries(entity.getRejectedIndustries())
                .tuitionAffordability(entity.getTuitionAffordability())
                .stayInProvince(entity.getStayInProvince())
                .familyResources(entity.getFamilyResources())
                .careerDevPath(entity.getCareerDevPath())
                .rejectedDirections(entity.getRejectedDirections())
                .intendedMajor(entity.getIntendedMajor())
                .targetCity(entity.getTargetCity())
                .budgetTotal(entity.getBudgetTotal())
                .acceptAbroad(entity.getAcceptAbroad())
                .build();
    }
}
