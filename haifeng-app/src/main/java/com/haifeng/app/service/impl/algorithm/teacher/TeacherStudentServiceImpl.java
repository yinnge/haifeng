package com.haifeng.app.service.impl.algorithm.teacher;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentAddDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentQueryDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentUpdateDTO;
import com.haifeng.app.service.algorithm.teacher.TeacherStudentService;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentListVO;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentVO;
import com.haifeng.common.entity.algorithm.teacher.TeacherStudent;
import com.haifeng.common.entity.algorithm.wish.WishGroupSnapshot;
import com.haifeng.common.entity.algorithm.wish.WishMajorSnapshot;
import com.haifeng.common.entity.algorithm.wish.WishPlan;
import com.haifeng.common.enums.GaokaoProfileEnums;
import com.haifeng.common.enums.ReformModelEnum;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.teacher.TeacherStudentMapper;
import com.haifeng.common.mapper.algorithm.wish.WishGroupSnapshotMapper;
import com.haifeng.common.mapper.algorithm.wish.WishMajorSnapshotMapper;
import com.haifeng.common.mapper.algorithm.wish.WishPlanMapper;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.util.SecurityUtil;
import com.haifeng.common.util.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 教师学生管理服务实现
 * <p>档案校验规则（科目/分数/枚举/省份与选科锁定）与 {@code GaokaoArchiveServiceImpl} 保持一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeacherStudentServiceImpl implements TeacherStudentService {

    private final TeacherStudentMapper teacherStudentMapper;
    private final WishPlanMapper wishPlanMapper;
    private final WishGroupSnapshotMapper wishGroupSnapshotMapper;
    private final WishMajorSnapshotMapper wishMajorSnapshotMapper;
    private final ProvinceReformService provinceReformService;
    private final AdmissionGroupConfigService admissionGroupConfigService;

    // 3+1+2 首选科目
    private static final List<String> SUBJECTS_FIRST_312 = Arrays.asList("物理", "历史");
    // 3+1+2 再选科目
    private static final List<String> SUBJECTS_SECOND_312 = Arrays.asList("化学", "生物", "政治", "地理");
    // 传统文理选项
    private static final List<String> SUBJECTS_TRADITIONAL = Arrays.asList("文科", "理科");
    /** 技术（浙江七选三） */
    private static final String TECHNOLOGY = "技术";

    private static final int MAX_MAIN_SUBJECT = 150;
    private static final int MAX_ELECTIVE_SUBJECT = 100;
    private static final int MIN_STANDARD_SUBJECT = 60;
    private static final int MAX_STANDARD_SUBJECT = 300;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createStudent(TeacherStudentAddDTO dto) {
        Long teacherId = SecurityUtil.getCurrentMemberId();
        short unifiedYear = admissionGroupConfigService.get().unifiedYear();

        String reformModel = provinceReformService.getReformModel(dto.getGaokaoProvince(), unifiedYear);
        validateSubjects(dto, reformModel, dto.getGaokaoProvince());
        validateScores(dto, dto.getGaokaoProvince());
        validateEnums(dto);

        TeacherStudent entity = convertToEntity(dto, unifiedYear);
        entity.setId(SnowflakeIdGenerator.nextId());
        entity.setTeacherId(teacherId);
        entity.setName(dto.getName());
        entity.setReformModel(reformModel);
        entity.setCreatedAt(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        if (dto.getScore() != null && dto.getBatchLineScore() != null) {
            entity.setScoreAboveLine(effectiveTotalScore(dto) - dto.getBatchLineScore());
        }
        teacherStudentMapper.insert(entity);
        log.info("教师 {} 创建学生成功: studentId={}, name={}", teacherId, entity.getId(), dto.getName());
        return entity.getId();
    }

    @Override
    public IPage<TeacherStudentListVO> pageStudents(TeacherStudentQueryDTO dto) {
        Long teacherId = SecurityUtil.getCurrentMemberId();
        Page<TeacherStudent> p = new Page<>(dto.getPage(), dto.getSize());
        LambdaQueryWrapper<TeacherStudent> wrapper = new LambdaQueryWrapper<TeacherStudent>()
                .eq(TeacherStudent::getTeacherId, teacherId)
                .like(StringUtils.hasText(dto.getName()), TeacherStudent::getName, dto.getName())
                .orderByDesc(TeacherStudent::getCreatedAt);
        IPage<TeacherStudent> page = teacherStudentMapper.selectPage(p, wrapper);

        // 批量查询已填报的学生，避免 N+1
        Set<Long> plannedIds = Set.of();
        List<Long> studentIds = page.getRecords().stream().map(TeacherStudent::getId).collect(Collectors.toList());
        if (!studentIds.isEmpty()) {
            plannedIds = wishPlanMapper.selectList(
                            new LambdaQueryWrapper<WishPlan>()
                                    .in(WishPlan::getStudentId, studentIds)
                                    .select(WishPlan::getStudentId))
                    .stream().map(WishPlan::getStudentId).collect(Collectors.toSet());
        }
        final Set<Long> planned = plannedIds;

        Page<TeacherStudentListVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(s -> TeacherStudentListVO.builder()
                        .id(s.getId())
                        .name(s.getName())
                        .gaokaoProvince(s.getGaokaoProvince())
                        .gaokaoYear(s.getGaokaoYear())
                        .score(s.getScore())
                        .subjectType(s.getSubjectType())
                        .hasArchive(s.getGaokaoProvince() != null)
                        .hasPlan(planned.contains(s.getId()))
                        .build())
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public TeacherStudentVO getStudent(Long studentId) {
        TeacherStudent student = getOwnedStudent(studentId);
        TeacherStudentVO vo = new TeacherStudentVO();
        BeanUtils.copyProperties(student, vo);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStudent(Long studentId, TeacherStudentUpdateDTO dto) {
        TeacherStudent existing = getOwnedStudent(studentId);
        short unifiedYear = admissionGroupConfigService.get().unifiedYear();

        // 省份锁定：一经创建不可改
        if (StringUtils.hasText(dto.getGaokaoProvince())
                && !dto.getGaokaoProvince().equals(existing.getGaokaoProvince())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "高考省份保存后不可修改");
        }
        // 选科锁定：确认后不可改
        if (StringUtils.hasText(existing.getSubjectType())
                && (!java.util.Objects.equals(existing.getSubjectType(), dto.getSubjectType())
                || !java.util.Objects.equals(existing.getSecondSubjectType(), dto.getSecondSubjectType())
                || !java.util.Objects.equals(existing.getThirdSubjectType(), dto.getThirdSubjectType()))) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "选科已确认，保存后不可更改");
        }

        String reformModel = provinceReformService.getReformModel(existing.getGaokaoProvince(), unifiedYear);
        validateSubjects(dto, reformModel, existing.getGaokaoProvince());
        validateScores(dto, existing.getGaokaoProvince());
        validateEnums(dto);

        updateExistingFromDto(existing, dto, reformModel, unifiedYear);
        if (StringUtils.hasText(dto.getName())) {
            existing.setName(dto.getName().trim());
        }
        existing.setUpdatedAt(OffsetDateTime.now());
        teacherStudentMapper.updateById(existing);
        log.info("教师更新学生成功: studentId={}, name={}", studentId, existing.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteStudent(Long studentId) {
        TeacherStudent student = getOwnedStudent(studentId);

        // 物理清空该学生的志愿表（plan + 快照）
        List<WishPlan> plans = wishPlanMapper.selectList(
                new LambdaQueryWrapper<WishPlan>().eq(WishPlan::getStudentId, studentId));
        for (WishPlan plan : plans) {
            List<WishGroupSnapshot> groups = wishGroupSnapshotMapper.selectList(
                    new LambdaQueryWrapper<WishGroupSnapshot>().eq(WishGroupSnapshot::getPlanId, plan.getId()));
            if (!groups.isEmpty()) {
                List<Integer> groupIds = groups.stream().map(WishGroupSnapshot::getId).collect(Collectors.toList());
                wishMajorSnapshotMapper.delete(
                        new LambdaQueryWrapper<WishMajorSnapshot>().in(WishMajorSnapshot::getGroupSnapshotId, groupIds));
                wishGroupSnapshotMapper.delete(
                        new LambdaQueryWrapper<WishGroupSnapshot>().eq(WishGroupSnapshot::getPlanId, plan.getId()));
            }
            wishPlanMapper.physicalDeleteById(plan.getId());
        }

        teacherStudentMapper.deleteById(studentId);
        log.info("教师 {} 物理删除学生: studentId={}, name={}", SecurityUtil.getCurrentMemberId(), studentId, student.getName());
    }

    @Override
    public TeacherStudent getOwnedStudent(Long studentId) {
        Long teacherId = SecurityUtil.getCurrentMemberId();
        TeacherStudent student = teacherStudentMapper.selectById(studentId);
        if (student == null || !teacherId.equals(student.getTeacherId())) {
            throw new BusinessException(ResultCode.TEACHER_STUDENT_NOT_FOUND);
        }
        return student;
    }

    // ==================== 校验（与 GaokaoArchiveServiceImpl 保持一致） ====================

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

    private void validateScores(GaokaoArchiveSaveDTO dto, String province) {
        validateTotalScore(province, dto.getScore(), "高考文化总分");
        validateTotalScore(province, dto.getBatchLineScore(), "批次省控线");
        if (dto.getPolicyBonus() != null && (dto.getPolicyBonus() < 0 || dto.getPolicyBonus() > 50)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "政策加分须在0-50之间");
        }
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

    private int effectiveTotalScore(GaokaoArchiveSaveDTO dto) {
        return dto.getScore() + (dto.getPolicyBonus() != null ? dto.getPolicyBonus() : 0);
    }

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

    // ==================== 转换 ====================

    private TeacherStudent convertToEntity(GaokaoArchiveSaveDTO dto, short unifiedYear) {
        return TeacherStudent.builder()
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

    private void updateExistingFromDto(TeacherStudent existing, GaokaoArchiveSaveDTO dto, String reformModel,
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
}
