package com.haifeng.app.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.converter.SubjectsArrayConverter;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionUniversityGroupMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.GuestArchiveQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorSearchPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectEvaluationOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectFilterOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupMajorsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityPageVO;
import com.haifeng.app.vo.algorithm.admission.FavoriteGroupsVO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.entity.user.MemberFavorite;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.enums.FavoriteTargetType;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorSearchMapper;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorMatchCount;
import com.haifeng.common.mapper.university.SubjectEvaluationMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.mapper.user.MemberFavoriteMapper;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.util.SecurityUtil;
import com.haifeng.common.util.SubjectCategoryUtil;
import com.haifeng.common.service.algorithm.matcher.SubjectMatchResult;
import com.haifeng.common.service.algorithm.matcher.SubjectMatcher;
import com.haifeng.common.service.algorithm.safety.SafetyLevelService;
import com.haifeng.common.service.algorithm.safety.dto.SafetyBatchContext;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import com.haifeng.common.service.algorithm.matcher.ConstraintMatcherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdmissionQueryServiceImpl implements AdmissionQueryService {

    private final GuestArchiveResolver guestArchiveResolver;
    private final AdmissionGroupMapper admissionGroupMapper;
    private final AdmissionMajorScoreMapper admissionMajorScoreMapper;
    private final AdmissionMajorSearchMapper admissionMajorSearchMapper;
    private final UniversityMapper universityMapper;
    private final MemberFavoriteMapper memberFavoriteMapper;
    private final SubjectMatcher subjectMatcher;
    private final SafetyLevelService safetyLevelService;
    private final ConstraintMatcherService constraintMatcherService;
    private final BatchAliasResolver batchAliasResolver;
    private final GroupSafetyCache groupSafetyCache;
    private final SafetyComputeExecutor safetyComputeExecutor;
    private final SafetyComputeLock safetyComputeLock;
    private final AdmissionHistory admissionHistory;
    private final AdmissionMajorSearchPager majorSearchPager;
    private final AdmissionSubjectFilters subjectFilters;
    private final AdmissionConstraintFilters constraintFilters;
    private final AdmissionPlanTypeFilters planTypeFilters;
    private final AdmissionGroupConfigService admissionGroupConfigService;
    private final SubjectEvaluationMapper subjectEvaluationMapper;
    /** 该省选考科目池（浙江含「技术」），供 SQL 校验专业组选科要求的科目合法性 */
    private final ProvinceReformService provinceReformService;

    private static final List<String> EVALUATION_GRADE_ORDER = List.of("A+", "A", "A-", "B+", "B", "B-", "C+", "C", "C-");

    /** 批量加载专业明细时每组 IN 查询的 id 上限 */
    private static final int MAJOR_LOAD_BATCH_SIZE = 500;
    private static final int ADMISSION_YEAR_LOOKBACK = 4;

    @Override
    public IPage<AdmissionGroupPageVO> pageGroups(AdmissionGroupQueryDTO dto) {
        AdmissionGroupConfigService.Snapshot config = admissionGroupConfigService.get();
        MemberGaokao gaokao = resolveArchive(dto, config.unifiedYear());
        AdmissionSafetyRange range = new AdmissionSafetyRange(dto.getMinSafetyLevel(), dto.getMaxSafetyLevel());
        AdmissionGroupCriteria criteria = buildCriteria(dto, gaokao, config);
        boolean hasSafetyFilter = range.specified();
        int page = dto.getPage();
        int size = dto.getSize();
        long offset = (page - 1L) * size;
        AdmissionGroupSort sort = criteria.getSort() == null ? AdmissionGroupSort.SAFETY_ASC : criteria.getSort();
        boolean sortBySafety = sort.isSafety();

        List<AdmissionGroup> groups;
        Map<Integer, SafetyCalcResult> precomputedMaxSafety;
        // -1 = 翻页未返回总数；带安全系数区间时每一页都返回精确总数。
        long total = -1;
        if (hasSafetyFilter || sortBySafety) {
            List<AdmissionGroup> candidates = admissionGroupMapper.selectCandidatesByCondition(criteria);
            if (candidates.isEmpty() || (!hasSafetyFilter && offset >= candidates.size())) {
                return new Page<AdmissionGroupPageVO>(page, size).setTotal(hasSafetyFilter || page == 1 ? 0 : -1);
            }
            List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
            SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
            Comparator<BigDecimal> safetyOrder = sortBySafety ? AdmissionSafetyRange.order(sort == AdmissionGroupSort.SAFETY_ASC) : null;
            SafetyFilterResult filterResult = pageBySafety(candidates, gaokao, userConstraints, ctx,
                    range, safetyOrder, offset, size);
            if (hasSafetyFilter || page == 1) {
                total = filterResult.total();
            }
            groups = filterResult.pageGroups();
            precomputedMaxSafety = filterResult.safetyByGroupId();
        } else {
            groups = admissionGroupMapper.selectPageByCondition(criteria, size, offset);
            if (page == 1) {
                total = admissionGroupMapper.countByCondition(criteria);
            }
            if (groups.isEmpty()) {
                return new Page<AdmissionGroupPageVO>(page, size).setTotal(total);
            }
            List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
            SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
            List<Integer> pageMajorGroupIds = groups.stream().map(AdmissionGroup::getId).toList();
            Map<Integer, List<AdmissionMajorScore>> majorsByGroupId = loadMajorsByGroupIds(pageMajorGroupIds);
            precomputedMaxSafety = computePageGroupSafety(groups, gaokao, userConstraints, ctx, majorsByGroupId);
        }

        // 仅对当页补齐展示用的院校属性。
        Map<Long, University> universities = loadUniversities(groups);
        // 列表已在共享 SQL 中校验科类和选科，不再用收藏的旧展示规则重复判断。
        List<AdmissionGroupPageVO> voList = groups.stream()
                .map(group -> buildGroupVO(group, gaokao, precomputedMaxSafety.get(group.getId()),
                        universities, SubjectMatchResult.ok()))
                .toList();

        Page<AdmissionGroupPageVO> result = new Page<>(page, size);
        result.setRecords(voList);
        result.setTotal(total);
        return result;
    }

    @Override
    public IPage<AdmissionMajorSearchPageVO> searchMajors(AdmissionGroupQueryDTO dto) {
        AdmissionGroupConfigService.Snapshot config = admissionGroupConfigService.get();
        MemberGaokao gaokao = resolveArchive(dto, config.unifiedYear());
        AdmissionSafetyRange range = new AdmissionSafetyRange(dto.getMinSafetyLevel(), dto.getMaxSafetyLevel());
        return majorSearchPager.page(buildCriteria(dto, gaokao, config), gaokao, range, dto.getPage(), dto.getSize());
    }

    @Override
    public IPage<AdmissionUniversityPageVO> pageUniversities(AdmissionGroupQueryDTO dto) {
        AdmissionGroupConfigService.Snapshot config = admissionGroupConfigService.get();
        MemberGaokao gaokao = resolveArchive(dto, config.unifiedYear());
        AdmissionSafetyRange range = new AdmissionSafetyRange(dto.getMinSafetyLevel(), dto.getMaxSafetyLevel());
        AdmissionGroupCriteria criteria = buildCriteria(dto, gaokao, config);
        int page = dto.getPage();
        int size = dto.getSize();
        Page<AdmissionUniversityPageVO> result = new Page<>(page, size);
        List<AdmissionGroup> candidateRefs = admissionGroupMapper.selectCandidatesByCondition(criteria);
        if (candidateRefs.isEmpty()) {
            return result.setTotal(0);
        }
        List<Integer> candidateIds = candidateRefs.stream().map(AdmissionGroup::getId).toList();
        List<AdmissionGroup> summaries = loadGroupSummariesInOrder(candidateIds);
        if (summaries.isEmpty()) {
            return result.setTotal(0);
        }

        List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
        SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
        Map<Integer, SafetyCalcResult> safetyByGroupId =
                computeExactGroupSafety(summaries, gaokao, userConstraints, ctx);

        Map<UniversityKey, List<AdmissionGroup>> matchedByUniversity = new LinkedHashMap<>();
        for (AdmissionGroup group : summaries) {
            SafetyCalcResult safety = safetyByGroupId.get(group.getId());
            if (safety == null || !range.includes(safety.getSafetyLevel())) {
                continue;
            }
            matchedByUniversity.computeIfAbsent(UniversityKey.of(group), key -> new ArrayList<>()).add(group);
        }
        if (matchedByUniversity.isEmpty()) {
            return result.setTotal(0);
        }

        Map<Long, University> universities = loadUniversities(summaries);
        List<UniversityAggregate> aggregates = new ArrayList<>(matchedByUniversity.size());
        int order = 0;
        for (Map.Entry<UniversityKey, List<AdmissionGroup>> entry : matchedByUniversity.entrySet()) {
            aggregates.add(buildUniversityAggregate(entry.getKey(), entry.getValue(),
                    safetyByGroupId, universities, order++));
        }
        AdmissionGroupSort sort = criteria.getSort() == null ? AdmissionGroupSort.SAFETY_ASC : criteria.getSort();
        sortUniversityAggregates(aggregates, sort);

        result.setTotal(aggregates.size());
        int from = (int) Math.min((long) (page - 1) * size, aggregates.size());
        int to = Math.min(from + size, aggregates.size());
        List<UniversityAggregate> pageAggregates = aggregates.subList(from, to);
        if (pageAggregates.isEmpty()) {
            return result;
        }

        List<Integer> pageGroupIds = pageAggregates.stream()
                .flatMap(aggregate -> aggregate.tabGroups.stream())
                .map(AdmissionGroup::getId)
                .toList();
        Map<Integer, AdmissionGroup> fullGroups = new HashMap<>();
        for (AdmissionGroup full : loadGroupsInOrder(pageGroupIds)) {
            fullGroups.put(full.getId(), full);
        }
        Map<Integer, AdmissionMajorMatchCount> matchCounts = loadGroupMatchCounts(criteria, pageGroupIds);

        List<AdmissionUniversityPageVO> records = new ArrayList<>(pageAggregates.size());
        for (UniversityAggregate aggregate : pageAggregates) {
            AdmissionGroup representativeSummary = aggregate.representativeGroup;
            AdmissionGroup representativeFull = fullGroups.get(representativeSummary.getId());
            University university = aggregate.universityId == null ? null : universities.get(aggregate.universityId);
            List<AdmissionUniversityGroupVO> groupVos = new ArrayList<>(aggregate.tabGroups.size());
            for (AdmissionGroup summary : aggregate.tabGroups) {
                AdmissionGroup full = fullGroups.get(summary.getId());
                if (full == null) {
                    continue;
                }
                AdmissionGroupPageVO groupVo = buildGroupVO(full, gaokao, safetyByGroupId.get(summary.getId()),
                        universities, SubjectMatchResult.ok());
                AdmissionMajorMatchCount counts = matchCounts.get(summary.getId());
                groupVos.add(AdmissionUniversityGroupVO.builder()
                        .group(groupVo)
                        .matchedMajorCount(counts == null ? 0 : toInt(counts.getMatchedCount()))
                        .otherMajorCount(counts == null ? 0 : toInt(counts.getOtherCount()))
                        .build());
            }
            SafetyCalcResult representativeSafety = aggregate.representativeSafety;
            String universityName = representativeSummary.getUniversityName();
            if (universityName == null && university != null) {
                universityName = university.getName();
            }
            String cityName = representativeFull != null && representativeFull.getCityName() != null
                    ? representativeFull.getCityName()
                    : university == null ? null : university.getCityName();
            records.add(AdmissionUniversityPageVO.builder()
                    .universityId(aggregate.universityId)
                    .universityName(universityName)
                    .universityImageUrl(university == null ? null : university.getImageUrl())
                    .provinceName(university == null ? null : university.getProvinceName())
                    .cityName(cityName)
                    .category(university == null ? null : university.getCategory())
                    .nature(university == null ? null : university.getNature())
                    .educationLevel(university == null ? null : university.getEducationLevel())
                    .recommendationRate(university == null ? null : university.getRecommendationRate())
                    .hasDoctorate(university == null ? null : university.getHasDoctorate())
                    .hasMaster(university == null ? null : university.getHasMaster())
                    .department(university == null ? null : university.getDepartment())
                    .tags(university == null ? null : university.getTags())
                    .famousUnion(university == null ? null : university.getFamousUnion())
                    .safetyLevel(aggregate.rankableSafety ? representativeSafety.getSafetyLevel() : null)
                    .levelShort(representativeSafety == null ? null : representativeSafety.getLevelShort())
                    .safetyDescription(representativeSafety == null ? null : representativeSafety.getSafetyDescription())
                    .firstYear(representativeSafety != null && representativeSafety.isFirstYear())
                    .admissionCountTotal(aggregate.admissionCountTotal)
                    .enrollmentCountTotal(aggregate.enrollmentCountTotal)
                    .representativeGroupId(representativeSummary.getId())
                    .historyScores(representativeFull == null ? List.of()
                            : admissionHistory.scores(representativeFull.getHistory(), representativeFull.getYear()))
                    .groups(groupVos)
                    .build());
        }
        return result.setRecords(records);
    }

    @Override
    public AdmissionUniversityGroupMajorsVO universityGroupMajors(AdmissionUniversityGroupMajorQueryDTO dto) {
        AdmissionGroupConfigService.Snapshot config = admissionGroupConfigService.get();
        MemberGaokao gaokao = resolveArchive(dto, config.unifiedYear());
        AdmissionGroupCriteria criteria = buildCriteria(dto, gaokao, config);
        AdmissionGroup group = admissionGroupMapper.selectById(dto.getGroupId());
        if (group == null || Boolean.TRUE.equals(group.getIsDeleted())) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        if (!Objects.equals(gaokao.getGaokaoProvince(), group.getProvince())) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        if (!SubjectCategoryUtil.isVisible(group.getSubjectType(), SubjectCategoryUtil.resolve(gaokao))) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        List<AdmissionMajorScore> groupMajors = admissionMajorScoreMapper.selectList(
                new LambdaQueryWrapper<AdmissionMajorScore>()
                        .eq(AdmissionMajorScore::getGroupId, dto.getGroupId())
                        .eq(AdmissionMajorScore::getIsDeleted, false));
        if (groupMajors.isEmpty()) {
            return AdmissionUniversityGroupMajorsVO.builder()
                    .groupId(dto.getGroupId()).matched(List.of()).other(List.of()).build();
        }
        if (!subjectMatcher.matchAny(gaokao, group, groupMajors).isMatch()) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }

        List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
        SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
        Comparator<MajorSafety> order = Comparator
                .comparing((MajorSafety entry) -> entry.safety().getSafetyLevel(), AdmissionSafetyRange.order(false))
                .thenComparing(entry -> entry.major().getMajorCode(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(entry -> entry.major().getId());
        List<AdmissionMajorPageVO> orderedMajors = groupMajors.stream()
                .map(major -> new MajorSafety(major, safetyLevelService.calculateMajorSafety(gaokao, major, group,
                        admissionHistory.forSafety(major, group.getYear()), userConstraints, ctx)))
                .sorted(order)
                .map(entry -> admissionHistory.majorView(entry.major(), entry.safety(), group.getYear()))
                .toList();

        Set<Integer> matchedIds = admissionMajorSearchMapper
                .selectGroupMatchFlags(criteria, List.of(dto.getGroupId())).stream()
                .filter(flag -> Boolean.TRUE.equals(flag.getMatched()))
                .map(flag -> flag.getId())
                .collect(Collectors.toSet());
        List<AdmissionMajorPageVO> matched = new ArrayList<>();
        List<AdmissionMajorPageVO> other = new ArrayList<>();
        for (AdmissionMajorPageVO major : orderedMajors) {
            if (matchedIds.contains(major.getId())) {
                matched.add(major);
            } else {
                other.add(major);
            }
        }
        return AdmissionUniversityGroupMajorsVO.builder()
                .groupId(dto.getGroupId())
                .matched(matched)
                .other(other)
                .build();
    }

    @Override
    public AdmissionSubjectFilterOptionsVO subjectFilterOptions(GuestArchiveQueryDTO dto) {
        short year = admissionGroupConfigService.get().unifiedYear();
        return subjectFilters.resolve(resolveArchive(dto, year)).toOptions();
    }

    @Override
    public AdmissionSubjectEvaluationOptionsVO subjectEvaluationOptions() {
        String round = admissionGroupConfigService.get().evaluationRound();
        Set<String> available = new HashSet<>(subjectEvaluationMapper.selectAdmissionGrades(round));
        List<String> grades = EVALUATION_GRADE_ORDER.stream().filter(available::contains).toList();
        return new AdmissionSubjectEvaluationOptionsVO(round, grades);
    }

    @Override
    public List<AdmissionConstraintOptionVO> constraintFilterOptions() {
        return constraintFilters.options();
    }

    @Override
    public List<String> planTypeOptions() {
        return planTypeFilters.options();
    }

    private MemberGaokao resolveArchive(GuestArchiveQueryDTO dto, short unifiedYear) {
        // 已登录优先服务端档案；游客用请求组装临时档案（不落库）。
        MemberGaokao gaokao = guestArchiveResolver.resolve(dto, unifiedYear);
        if (gaokao == null) {
            throw new BusinessException(ResultCode.GAOKAO_ARCHIVE_NOT_FOUND);
        }
        return gaokao;
    }

    private AdmissionGroupCriteria buildCriteria(AdmissionGroupQueryDTO dto, MemberGaokao gaokao,
                                                 AdmissionGroupConfigService.Snapshot config) {
        AdmissionSubjectFilters.Profile subjects = subjectFilters.resolve(gaokao);
        List<String> required = subjects.validateRequiredSubjects(dto.getRequiredSubjects());
        AdmissionGroupSort sort = dto.getSort() == null ? AdmissionGroupSort.SAFETY_ASC : dto.getSort();
        String province = gaokao.getGaokaoProvince();
        String batchAliases = SubjectsArrayConverter.toPgArrayLiteral(batchAliasResolver.resolve(province, dto.getBatch()));
        String userSubjects = SubjectsArrayConverter.toPgArrayLiteral(subjects.comparableSubjects());
        // 科目白名单统一为 7 门（含技术），全省份适用；不再按省份科目池卡「技术」
        String groupSubjects = SubjectsArrayConverter.toPgArrayLiteral(ProvinceReformService.ALL_ELECTIVE_SUBJECTS);
        // 教师代填按当前学生档案年份回看历史数据；普通用户仍固定使用统一年份快照
        short targetYear = (dto.getStudentId() != null && gaokao.getGaokaoYear() != null)
                ? gaokao.getGaokaoYear()
                : config.unifiedYear();
        List<AdmissionGroupQueryDTO.Location> locations = dto.getLocations();
        List<String> evaluationGrades = dto.getEvaluationGrades();
        boolean filterByEvaluation = evaluationGrades != null && !evaluationGrades.isEmpty();
        return AdmissionGroupCriteria.builder()
                .province(province).batchAliases(batchAliases)
                .startYear((short) (targetYear - ADMISSION_YEAR_LOOKBACK)).endYear(targetYear)
                .subjectCategories(SubjectCategoryUtil.visibleGroupCategories(subjects.subjectCategory()))
                .userSubjects(userSubjects == null ? "{}" : userSubjects)
                .groupSubjects(groupSubjects == null ? "{}" : groupSubjects)
                .requiredSubjects(required)
                .minTuition(dto.getMinTuition()).maxTuition(dto.getMaxTuition())
                .universityName(dto.getUniversityName()).majorName(dto.getMajorName()).cityName(dto.getCityName())
                .planTypes(planTypeFilters.resolve(dto.getPlanTypes()))
                .sort(sort)
                .locations(locations == null ? null : locations.stream()
                        .map(location -> new AdmissionGroupCriteria.Location(location.getProvinceName(), location.getCities()))
                        .toList())
                .tags(dto.getTags()).famousUnion(dto.getFamousUnion()).nature(dto.getNature())
                .educationLevel(dto.getEducationLevel()).category(dto.getCategory()).department(dto.getDepartment())
                .catalogMajorIds(dto.getCatalogMajorIds())
                .evaluationGrades(evaluationGrades)
                .evaluationRound(filterByEvaluation ? config.evaluationRound() : null)
                .build();
    }

    /**
     * 对全部候选按安全系数过滤或排序，再回查当页的完整行。
     * 缓存下界只能用于排除；排序和展示只使用精确值。
     */
    private SafetyFilterResult pageBySafety(List<AdmissionGroup> candidates,
                                            MemberGaokao gaokao,
                                            List<String> userConstraints,
                                            SafetyBatchContext ctx,
                                            AdmissionSafetyRange range,
                                            Comparator<BigDecimal> safetyOrder,
                                            long offset,
                                            int size) {
        String fingerprint = groupSafetyCache.fingerprint(gaokao, userConstraints, ctx);
        List<Integer> candidateIds = candidates.stream().map(AdmissionGroup::getId).toList();
        Map<Integer, GroupSafetyCache.CachedSafety> initialCache = groupSafetyCache.getAll(fingerprint, candidateIds);
        boolean needsCompute = candidateIds.stream().anyMatch(id -> needsExactSafety(initialCache.get(id), range.max()));
        // 热查询不获取计算锁；只有需要实际计算时才做单飞控制。
        String lockToken = needsCompute ? safetyComputeLock.tryAcquire(fingerprint) : null;
        Map<Integer, SafetyCalcResult> safetyByGroupId = new HashMap<>(candidates.size());
        try {
            Map<Integer, GroupSafetyCache.CachedSafety> cached = initialCache;
            if (needsCompute && lockToken == null) {
                safetyComputeLock.awaitReadyOrTimeout(fingerprint, 0);
                cached = groupSafetyCache.getAll(fingerprint, candidateIds);
            }
            List<Integer> pending = new ArrayList<>();
            for (int i = 0; i < candidateIds.size(); i++) {
                Integer groupId = candidateIds.get(i);
                GroupSafetyCache.CachedSafety entry = cached.get(groupId);
                if (needsExactSafety(entry, range.max())) {
                    pending.add(i);
                } else if (entry.exact() && range.includes(entry.result().getSafetyLevel())) {
                    safetyByGroupId.put(groupId, entry.result());
                }
            }
            if (!pending.isEmpty()) {
                computePendingSafety(candidates, candidateIds, pending, fingerprint, gaokao,
                        userConstraints, ctx, range, safetyByGroupId);
            }
            if (lockToken != null) {
                safetyComputeLock.markReady(fingerprint);
            }
        } finally {
            if (lockToken != null) {
                safetyComputeLock.release(fingerprint, lockToken);
            }
        }

        List<Integer> matchedIds = new ArrayList<>(safetyByGroupId.size());
        for (Integer groupId : candidateIds) {
            if (safetyByGroupId.containsKey(groupId)) {
                matchedIds.add(groupId);
            }
        }

        if (safetyOrder != null) {
            // 稳定排序：同系数时保留 SQL 顺序（默认先比较计划招生人数）。
            matchedIds.sort(Comparator.comparing(id -> safetyByGroupId.get(id).getSafetyLevel(), safetyOrder));
        }
        int fromIndex = (int) Math.min(offset, matchedIds.size());
        int toIndex = fromIndex + Math.min(size, matchedIds.size() - fromIndex);
        List<Integer> pageIds = matchedIds.subList(fromIndex, toIndex);
        List<AdmissionGroup> pageGroups = loadGroupsInOrder(pageIds);

        Map<Integer, SafetyCalcResult> pageSafety = new HashMap<>(pageIds.size());
        for (Integer groupId : pageIds) {
            pageSafety.put(groupId, safetyByGroupId.get(groupId));
        }
        return new SafetyFilterResult(matchedIds.size(), pageGroups, pageSafety);
    }

    private boolean needsExactSafety(GroupSafetyCache.CachedSafety cached, BigDecimal upperBound) {
        if (cached == null) {
            return true;
        }
        if (cached.exact()) {
            return false;
        }
        BigDecimal lowerBound = cached.result().getSafetyLevel();
        // 下界已达到区间上界时，只用于排除，不用于排序或展示。
        return lowerBound == null || upperBound == null || lowerBound.compareTo(upperBound) < 0;
    }

    /** 组级系数计算的分块大小：限制单次加载的专业明细峰值内存（2 核 4G 小机器友好） */
    private static final int SAFETY_COMPUTE_CHUNK = 1500;

    /**
     * 计算"待定"候选的组级安全系数：只加载这些组的专业明细，分块并行计算，结果回写缓存。
     * <p>被上界剪枝的组只得到下界（exact=false），没有到达剪枝条件的组是精确值（exact=true）。
     */
    private void computePendingSafety(List<AdmissionGroup> candidates,
                                      List<Integer> candidateIds,
                                      List<Integer> pending,
                                      String fingerprint,
                                      MemberGaokao gaokao,
                                      List<String> userConstraints,
                                      SafetyBatchContext ctx,
                                      AdmissionSafetyRange range,
                                      Map<Integer, SafetyCalcResult> safetyByGroupId) {
        int pendingCount = pending.size();
        Map<Integer, GroupSafetyCache.CachedSafety> toCache = new HashMap<>(pendingCount);

        // 分块：每块只加载一批专业明细，避免一次性把几万条明细（含 history jsonb）全顶在堆上
        for (int from = 0; from < pendingCount; from += SAFETY_COMPUTE_CHUNK) {
            int to = Math.min(from + SAFETY_COMPUTE_CHUNK, pendingCount);
            List<Integer> chunkIndices = pending.subList(from, to);
            List<Integer> chunkIds = chunkIndices.stream()
                    .map(candidateIds::get)
                    .collect(Collectors.toList());
            Map<Integer, List<AdmissionMajorScore>> majorsByGroupId = loadMajorsByGroupIds(chunkIds);

            List<GroupSafetyCalculation> calculations =
                    safetyComputeExecutor.mapOrdered(chunkIndices.size(), k -> {
                        int index = chunkIndices.get(k);
                        AdmissionGroup candidate = candidates.get(index);
                        List<AdmissionMajorScore> majors =
                                majorsByGroupId.getOrDefault(candidate.getId(), Collections.emptyList());
                        return calculateGroupMaxSafetyBounded(candidate, gaokao, userConstraints, majors,
                                ctx, range.max());
                    });

            for (int k = 0; k < chunkIndices.size(); k++) {
                int index = chunkIndices.get(k);
                Integer groupId = candidateIds.get(index);
                GroupSafetyCalculation calculation = calculations.get(k);
                // 非精确 = 命中上界剪枝 = 整组必然不在区间内
                if (calculation.exact()
                        && range.includes(calculation.result().getSafetyLevel())) {
                    safetyByGroupId.put(groupId, calculation.result());
                }
                toCache.put(groupId, calculation.exact()
                        ? GroupSafetyCache.CachedSafety.exact(calculation.result())
                        : GroupSafetyCache.CachedSafety.lowerBound(calculation.result()));
            }
            // 本块明细已用完，尽早释放引用（剩余的块再各自加载）
            majorsByGroupId.clear();
        }
        groupSafetyCache.putAll(fingerprint, toCache);
    }

    /**
     * 使用数据库排序且无安全系数区间时，只计算当页精确系数并写入缓存。
     */
    private Map<Integer, SafetyCalcResult> computePageGroupSafety(List<AdmissionGroup> groups,
                                                                  MemberGaokao gaokao,
                                                                  List<String> userConstraints,
                                                                  SafetyBatchContext ctx,
                                                                  Map<Integer, List<AdmissionMajorScore>> majorsByGroupId) {
        String fingerprint = groupSafetyCache.fingerprint(gaokao, userConstraints, ctx);
        List<GroupSafetyCalculation> calculations = safetyComputeExecutor.mapOrdered(groups.size(), k -> {
            AdmissionGroup group = groups.get(k);
            List<AdmissionMajorScore> majors =
                    majorsByGroupId.getOrDefault(group.getId(), Collections.emptyList());
            return calculateGroupMaxSafetyBounded(group, gaokao, userConstraints, majors,
                    ctx, null);
        });

        Map<Integer, SafetyCalcResult> safetyByGroupId = new HashMap<>(groups.size());
        Map<Integer, GroupSafetyCache.CachedSafety> toCache = new HashMap<>(groups.size());
        for (int k = 0; k < groups.size(); k++) {
            Integer groupId = groups.get(k).getId();
            GroupSafetyCalculation calculation = calculations.get(k);
            safetyByGroupId.put(groupId, calculation.result());
            toCache.put(groupId, GroupSafetyCache.CachedSafety.exact(calculation.result()));
        }
        groupSafetyCache.putAll(fingerprint, toCache);
        return safetyByGroupId;
    }

    /**
     * 筛选结果：命中总数（用于分页）+ 当页完整行 + 当页各组的精确组级系数。
     */
    private record SafetyFilterResult(long total,
                                      List<AdmissionGroup> pageGroups,
                                      Map<Integer, SafetyCalcResult> safetyByGroupId) {
    }

    /**
     * 组级系数计算结果。{@code exact=false} 表示该值是"上界剪枝"得到的中途下界，
     * 只能得出"该组不匹配"的结论，不能用于展示。
     */
    private record GroupSafetyCalculation(SafetyCalcResult result, boolean exact) {
    }

    /**
     * 批量加载专业明细（按 500 个 groupId 分批 IN 查询）
     * <p>
     * 列表/筛选只用得到「所属组 + 专业代码 + 约束条件 + 历史 jsonb」，其余字段（名称、学费、简介…）
     * 不参与计算，显式投影可显著减小传输与反序列化开销。
     */
    private Map<Integer, List<AdmissionMajorScore>> loadMajorsByGroupIds(List<Integer> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, List<AdmissionMajorScore>> result = new HashMap<>();
        for (int i = 0; i < groupIds.size(); i += MAJOR_LOAD_BATCH_SIZE) {
            List<Integer> batch = groupIds.subList(i, Math.min(i + MAJOR_LOAD_BATCH_SIZE, groupIds.size()));
            List<AdmissionMajorScore> majors = admissionMajorScoreMapper.selectList(
                    new LambdaQueryWrapper<AdmissionMajorScore>()
                            .select(
                                    AdmissionMajorScore::getId,
                                    AdmissionMajorScore::getGroupId,
                                    AdmissionMajorScore::getMajorCode,
                                    AdmissionMajorScore::getConstraints,
                                    AdmissionMajorScore::getHistory
                            )
                            .in(AdmissionMajorScore::getGroupId, batch)
                            .eq(AdmissionMajorScore::getIsDeleted, false)
            );
            for (AdmissionMajorScore major : majors) {
                result.computeIfAbsent(major.getGroupId(), k -> new ArrayList<>()).add(major);
            }
        }
        return result;
    }

    /**
     * 按给定 id 顺序回查完整的专业组行（安全系数筛选分支：筛选阶段只用 id/year/batch，
     * 分页确定后再取当页的完整字段）。逻辑删除由 MP 全局条件自动过滤。
     */
    private List<AdmissionGroup> loadGroupsInOrder(List<Integer> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<AdmissionGroup> rows = admissionGroupMapper.selectList(
                new LambdaQueryWrapper<AdmissionGroup>().in(AdmissionGroup::getId, groupIds));
        Map<Integer, AdmissionGroup> byId = new HashMap<>(rows.size());
        for (AdmissionGroup row : rows) {
            byId.put(row.getId(), row);
        }
        List<AdmissionGroup> ordered = new ArrayList<>(groupIds.size());
        for (Integer groupId : groupIds) {
            AdmissionGroup row = byId.get(groupId);
            if (row != null) {
                ordered.add(row);
            }
        }
        return ordered;
    }

    /**
     * 按当前页用到的 universityId 批量取院校属性（图片 + 供条件筛选的院校字段）。
     * 走主键 IN（每页至多 size 个 id），一次查询补齐 imageUrl / provinceName / category / nature /
     * recommendationRate / hasDoctorate / hasMaster / department / tags / famousUnion；
     * 院校不存在或已下架（status != 1）时不入 map，对应字段为 null，前端图片需占位兜底。
     * <p>
     * tags / famousUnion 为 text[]，实体已挂 StringListTypeHandler + autoResultMap=true，
     * 走 MP 内置 selectList（非自定义 @Select）即可正确映射为 List&lt;String&gt;。
     */
    private Map<Long, University> loadUniversities(List<AdmissionGroup> groups) {
        if (groups == null || groups.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> universityIds = groups.stream()
                .map(AdmissionGroup::getUniversityId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (universityIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<University> universities = universityMapper.selectList(
                new LambdaQueryWrapper<University>()
                        .select(
                                University::getId,
                                University::getName,
                                University::getImageUrl,
                                University::getProvinceName,
                                University::getCityName,
                                University::getCategory,
                                University::getNature,
                                University::getEducationLevel,
                                University::getRecommendationRate,
                                University::getHasDoctorate,
                                University::getHasMaster,
                                University::getDepartment,
                                University::getTags,
                                University::getFamousUnion
                        )
                        .in(University::getId, universityIds)
                        .eq(University::getStatus, 1)
        );
        Map<Long, University> result = new HashMap<>();
        for (University university : universities) {
            result.put(university.getId(), university);
        }
        return result;
    }

    /**
     * 计算组级最大安全系数，并支持「上界剪枝」。缺失的专业系数不参与取最大值；
     * 全组缺失时保持缺失，不退化成 0（0 会被展示成"禁"）。
     *
     * <p>组级系数 = 组内各专业系数的最大值。档位筛选的区间是 {@code [min, max)}，因此：</p>
     * <ul>
     *   <li>一旦某个专业已 ≥ {@code max}，整组最大值必然 ≥ {@code max} ⇒ 该组一定不在区间内，
     *       可以立刻停止计算（此时返回的是"下界"，{@code exact=false}）；</li>
     *   <li>否则必须算完全部专业才能确定最大值（返回精确值，{@code exact=true}）。</li>
     * </ul>
     *
     * <p>注意：本方法只做"上界剪枝"，不做"早接受"——因为组级最大值可能被后面更高的专业抬高，
     * 提前接受会得到偏低的展示值。</p>
     *
     * @param upperBoundExclusive 筛选区间上界（不含）；{@code null} 表示不剪枝、始终返回精确值
     */
    private GroupSafetyCalculation calculateGroupMaxSafetyBounded(AdmissionGroup group,
                                                                  MemberGaokao gaokao,
                                                                  List<String> userConstraints,
                                                                  List<AdmissionMajorScore> majors,
                                                                  SafetyBatchContext ctx,
                                                                  BigDecimal upperBoundExclusive) {
        if (majors.isEmpty()) {
            return new GroupSafetyCalculation(
                    SafetyCalcResult.insufficient("该专业组暂无专业明细数据"), true);
        }

        SafetyCalcResult best = null;
        String firstInsufficientReason = null;

        for (AdmissionMajorScore major : majors) {
            List<AdmissionGroup> historyGroups = admissionHistory.forSafety(major, group.getYear());
            SafetyCalcResult result = safetyLevelService.calculateMajorSafety(
                    gaokao, major, group, historyGroups, userConstraints, ctx
            );

            if (result.getSafetyLevel() == null) {
                if (firstInsufficientReason == null) {
                    firstInsufficientReason = result.getSafetyDescription();
                }
                continue;
            }
            if (best == null || result.getSafetyLevel().compareTo(best.getSafetyLevel()) > 0) {
                best = result;
            }
            if (upperBoundExclusive != null && best.getSafetyLevel().compareTo(upperBoundExclusive) >= 0) {
                // 整组最大值已越过上界，必然不匹配：剩下专业不用算，但此值只是下界
                return new GroupSafetyCalculation(best, false);
            }
        }

        if (best != null) {
            return new GroupSafetyCalculation(best, true);
        }
        // 新组与断档严格区分：组内所有专业均无历史录取条目 = 首年招生，概率不可用，
        // 不能进入 ScoreBasedCalculator 的断档检测，也不与「有历史但数据不足」混为一谈。
        boolean anyHistory = majors.stream()
                .anyMatch(major -> admissionHistory.hasHistory(major, group.getYear()));
        if (!anyHistory) {
            return new GroupSafetyCalculation(SafetyCalcResult.firstYear(), true);
        }
        return new GroupSafetyCalculation(SafetyCalcResult.insufficient(firstInsufficientReason != null
                ? firstInsufficientReason : "组内专业均缺少历史数据"), true);
    }

    @Override
    public List<Integer> listExistingGroupIds(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        // selectList 受全局逻辑删除拦截器影响，会自动附加 is_deleted=false，
        // 因此已被物理删除或禁用的组都不会出现在结果中，返回即"当前有效的组"。
        List<AdmissionGroup> found = admissionGroupMapper.selectList(
                new LambdaQueryWrapper<AdmissionGroup>()
                        .select(AdmissionGroup::getId)
                        .in(AdmissionGroup::getId, ids)
        );
        return found.stream().map(AdmissionGroup::getId).collect(Collectors.toList());
    }

    @Override
    public FavoriteGroupsVO favoriteGroups(GuestArchiveQueryDTO dto) {
        Long memberId = SecurityUtil.getCurrentMemberId();
        if (memberId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        // 1. 取该用户全部专业组收藏（不分页），按收藏时间倒序；targetId 为 Long，存储时即 group 的 Integer id
        List<MemberFavorite> favorites = memberFavoriteMapper.selectList(
                new LambdaQueryWrapper<MemberFavorite>()
                        .select(MemberFavorite::getTargetId)
                        .eq(MemberFavorite::getMemberId, memberId)
                        .eq(MemberFavorite::getTargetType, FavoriteTargetType.ADMISSION_GROUP)
                        .orderByDesc(MemberFavorite::getCreatedAt)
                        .orderByDesc(MemberFavorite::getId)
        );
        if (favorites.isEmpty()) {
            return emptyFavoriteGroups();
        }
        List<Integer> groupIds = favorites.stream()
                .map(MemberFavorite::getTargetId)
                .filter(Objects::nonNull)
                .map(Long::intValue)
                .distinct()
                .collect(Collectors.toList());
        if (groupIds.isEmpty()) {
            return emptyFavoriteGroups();
        }

        // 2. 按 id 批量取组；全局逻辑删除自动过滤已下架的组，物理删除则直接查不到。保持收藏顺序
        List<AdmissionGroup> groups = admissionGroupMapper.selectList(
                new LambdaQueryWrapper<AdmissionGroup>().in(AdmissionGroup::getId, groupIds));
        Map<Integer, AdmissionGroup> groupById = groups.stream()
                .collect(Collectors.toMap(AdmissionGroup::getId, g -> g, (a, b) -> a, LinkedHashMap::new));
        List<AdmissionGroup> orderedGroups = groupIds.stream()
                .map(groupById::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        // 收藏记录仍在但组已不存在 = 后台下架/删除，单独返回让前端提示并清理，避免静默消失
        List<Long> invalidIds = groupIds.stream()
                .filter(id -> !groupById.containsKey(id))
                .map(Integer::longValue)
                .collect(Collectors.toList());
        if (orderedGroups.isEmpty()) {
            // 全部失效时无需解析档案（没有组可算安全系数），直接返回失效清单
            return FavoriteGroupsVO.builder()
                    .groups(Collections.emptyList())
                    .invalidIds(invalidIds)
                    .build();
        }

        // 3. 档案解析（登录用户用服务端档案，缺失时用请求携带的游客档案）
        MemberGaokao gaokao = resolveArchive(dto, admissionGroupConfigService.get().unifiedYear());

        // 4. 复用 pageGroups 的批量预取与 VO 构建逻辑，安全系数口径与专业组列表完全一致
        List<Integer> validIds = orderedGroups.stream()
                .map(AdmissionGroup::getId)
                .collect(Collectors.toList());
        List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
        SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
        Map<Integer, List<AdmissionMajorScore>> majorsByGroupId = loadMajorsByGroupIds(validIds);
        Map<Long, University> universities = loadUniversities(orderedGroups);

        List<AdmissionGroupPageVO> voList = new ArrayList<>(orderedGroups.size());
        for (AdmissionGroup group : orderedGroups) {
            List<AdmissionMajorScore> majors =
                    majorsByGroupId.getOrDefault(group.getId(), Collections.emptyList());
            SafetyCalcResult maxSafety = calculateGroupMaxSafetyBounded(
                    group, gaokao, userConstraints, majors, ctx, null).result();
            voList.add(buildGroupVO(group, gaokao, maxSafety, universities,
                    matchFavoriteSubjects(gaokao, group, majors)));
        }
        return FavoriteGroupsVO.builder()
                .groups(voList)
                .invalidIds(invalidIds)
                .build();
    }

    private FavoriteGroupsVO emptyFavoriteGroups() {
        return FavoriteGroupsVO.builder()
                .groups(Collections.emptyList())
                .invalidIds(Collections.emptyList())
                .build();
    }

    @Override
    public IPage<AdmissionMajorPageVO> pageMajors(AdmissionMajorQueryDTO dto) {
        // 同 pageGroups：已登录用服务端档案，游客用请求携带的本地档案
        MemberGaokao gaokao = resolveArchive(dto, admissionGroupConfigService.get().unifiedYear());

        AdmissionGroup group = admissionGroupMapper.selectById(dto.getGroupId());
        if (group == null || Boolean.TRUE.equals(group.getIsDeleted())) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        if (!gaokao.getGaokaoProvince().equals(group.getProvince())) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        // 与列表同口径：其它科类的专业组对该考生不可见
        if (!SubjectCategoryUtil.isVisible(group.getSubjectType(), SubjectCategoryUtil.resolve(gaokao))) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }
        // 方案 A：与列表同口径，组内任一有效明细满足考生选科即可查看（3+3 的「不分文理」只放开科类）
        List<AdmissionMajorScore> groupMajors = admissionMajorScoreMapper.selectList(
                new LambdaQueryWrapper<AdmissionMajorScore>()
                        .eq(AdmissionMajorScore::getGroupId, dto.getGroupId())
                        .eq(AdmissionMajorScore::getIsDeleted, false));
        if (!subjectMatcher.matchAny(gaokao, group, groupMajors).isMatch()) {
            throw new BusinessException(ResultCode.ADMISSION_GROUP_NOT_FOUND);
        }

        String majorName = dto.getMajorName();
        String majorCode = dto.getMajorCode();
        List<AdmissionMajorScore> majors = groupMajors.stream()
                .filter(major -> majorName == null || majorName.isBlank()
                        || (major.getMajorName() != null && major.getMajorName().contains(majorName)))
                .filter(major -> majorCode == null || majorCode.isBlank()
                        || (major.getMajorCode() != null && major.getMajorCode().contains(majorCode)))
                .toList();
        long offset = (dto.getPage() - 1L) * dto.getSize();
        if (offset >= majors.size()) {
            // 保持原契约：无记录（含越界页）返回 total=0。
            return new Page<AdmissionMajorPageVO>(dto.getPage(), dto.getSize()).setTotal(0);
        }

        List<String> userConstraints = constraintMatcherService.matchConstraints(gaokao);
        SafetyBatchContext ctx = safetyLevelService.buildBatchContext(gaokao, userConstraints);
        Comparator<MajorSafety> order = Comparator
                .comparing((MajorSafety entry) -> entry.safety().getSafetyLevel(), AdmissionSafetyRange.order(false))
                .thenComparing(entry -> entry.major().getMajorCode(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(entry -> entry.major().getId());
        List<AdmissionMajorPageVO> voList = majors.stream()
                .map(major -> new MajorSafety(major, safetyLevelService.calculateMajorSafety(gaokao, major, group,
                        admissionHistory.forSafety(major, group.getYear()), userConstraints, ctx)))
                .sorted(order)
                .skip(offset)
                .limit(dto.getSize())
                .map(entry -> admissionHistory.majorView(entry.major(), entry.safety(), group.getYear()))
                .toList();

        Page<AdmissionMajorPageVO> result = new Page<>(dto.getPage(), dto.getSize());
        result.setRecords(voList);
        result.setTotal(majors.size());
        return result;
    }

    private record MajorSafety(AdmissionMajorScore major, SafetyCalcResult safety) {
    }

    private SubjectMatchResult matchFavoriteSubjects(MemberGaokao gaokao, AdmissionGroup group,
                                                     List<AdmissionMajorScore> majors) {
        String userCategory = SubjectCategoryUtil.resolve(gaokao);
        return SubjectCategoryUtil.isVisible(group.getSubjectType(), userCategory)
                ? subjectMatcher.matchAny(gaokao, group, majors)
                : SubjectMatchResult.fail("该专业组为" + group.getSubjectType() + "，与你的科类" + userCategory + "不符");
    }

    /**
     * 院校优先分组/排序只需要轻量标量字段；完整 history 仅在最终当页组装 VO 时加载。
     */
    private List<AdmissionGroup> loadGroupSummariesInOrder(List<Integer> groupIds) {
        Map<Integer, AdmissionGroup> byId = new HashMap<>();
        for (int i = 0; i < groupIds.size(); i += MAJOR_LOAD_BATCH_SIZE) {
            List<Integer> batch = groupIds.subList(i, Math.min(i + MAJOR_LOAD_BATCH_SIZE, groupIds.size()));
            List<AdmissionGroup> rows = admissionGroupMapper.selectList(new LambdaQueryWrapper<AdmissionGroup>()
                    .select(AdmissionGroup::getId, AdmissionGroup::getUniversityId, AdmissionGroup::getUniversityName,
                            AdmissionGroup::getYear, AdmissionGroup::getBatch, AdmissionGroup::getAdmissionCount,
                            AdmissionGroup::getEnrollmentCount, AdmissionGroup::getGroupCode)
                    .in(AdmissionGroup::getId, batch));
            for (AdmissionGroup row : rows) {
                byId.put(row.getId(), row);
            }
        }
        List<AdmissionGroup> ordered = new ArrayList<>(groupIds.size());
        for (Integer id : groupIds) {
            AdmissionGroup row = byId.get(id);
            if (row != null) {
                ordered.add(row);
            }
        }
        return ordered;
    }

    /**
     * 院校优先需要对全部候选组计算精确组级安全系数（用于聚合、区间筛选与排序），
     * 不接受上界剪枝得到的下界值；缓存命中精确值时直接复用。
     */
    private Map<Integer, SafetyCalcResult> computeExactGroupSafety(List<AdmissionGroup> groups,
                                                                    MemberGaokao gaokao,
                                                                    List<String> userConstraints,
                                                                    SafetyBatchContext ctx) {
        List<Integer> ids = groups.stream().map(AdmissionGroup::getId).toList();
        String fingerprint = groupSafetyCache.fingerprint(gaokao, userConstraints, ctx);
        Map<Integer, GroupSafetyCache.CachedSafety> cached = groupSafetyCache.getAll(fingerprint, ids);
        Map<Integer, SafetyCalcResult> result = new HashMap<>(ids.size());
        Map<Integer, AdmissionGroup> byId = new HashMap<>(groups.size());
        List<Integer> pendingIds = new ArrayList<>();
        for (AdmissionGroup group : groups) {
            byId.put(group.getId(), group);
            GroupSafetyCache.CachedSafety entry = cached.get(group.getId());
            if (entry != null && entry.exact()) {
                result.put(group.getId(), entry.result());
            } else {
                pendingIds.add(group.getId());
            }
        }
        if (pendingIds.isEmpty()) {
            return result;
        }
        Map<Integer, GroupSafetyCache.CachedSafety> toCache = new HashMap<>(pendingIds.size());
        for (int from = 0; from < pendingIds.size(); from += SAFETY_COMPUTE_CHUNK) {
            List<Integer> chunkIds = pendingIds.subList(from, Math.min(from + SAFETY_COMPUTE_CHUNK, pendingIds.size()));
            Map<Integer, List<AdmissionMajorScore>> majorsByGroupId = loadMajorsByGroupIds(chunkIds);
            List<GroupSafetyCalculation> calculations = safetyComputeExecutor.mapOrdered(chunkIds.size(), index -> {
                Integer groupId = chunkIds.get(index);
                return calculateGroupMaxSafetyBounded(byId.get(groupId), gaokao, userConstraints,
                        majorsByGroupId.getOrDefault(groupId, Collections.emptyList()), ctx, null);
            });
            for (int index = 0; index < chunkIds.size(); index++) {
                Integer groupId = chunkIds.get(index);
                SafetyCalcResult safety = calculations.get(index).result();
                result.put(groupId, safety);
                toCache.put(groupId, GroupSafetyCache.CachedSafety.exact(safety));
            }
        }
        groupSafetyCache.putAll(fingerprint, toCache);
        return result;
    }

    private UniversityAggregate buildUniversityAggregate(UniversityKey key, List<AdmissionGroup> matchedGroups,
                                                         Map<Integer, SafetyCalcResult> safetyByGroupId,
                                                         Map<Long, University> universities, int order) {
        List<AdmissionGroup> tabGroups = new ArrayList<>(matchedGroups);
        tabGroups.sort(groupTabComparator(safetyByGroupId));
        AdmissionGroup representative = null;
        SafetyCalcResult representativeSafety = null;
        for (AdmissionGroup group : matchedGroups) {
            SafetyCalcResult safety = safetyByGroupId.get(group.getId());
            if (!isRankableSafety(safety)) {
                continue;
            }
            if (representativeSafety == null
                    || safety.getSafetyLevel().compareTo(representativeSafety.getSafetyLevel()) > 0) {
                representative = group;
                representativeSafety = safety;
            }
        }
        boolean rankableSafety = representative != null;
        if (!rankableSafety) {
            representative = tabGroups.get(0);
            representativeSafety = safetyByGroupId.get(representative.getId());
        }
        University university = key.universityId() == null ? null : universities.get(key.universityId());
        return new UniversityAggregate(
                key.universityId(),
                tabGroups,
                representative,
                representativeSafety,
                rankableSafety,
                rankableSafety ? representativeSafety.getSafetyLevel() : null,
                sumCountsOrNull(matchedGroups, true),
                sumCountsOrNull(matchedGroups, false),
                university == null ? null : university.getRecommendationRate(),
                order);
    }

    private static Long sumCountsOrNull(List<AdmissionGroup> groups, boolean admissionCount) {
        long total = 0L;
        for (AdmissionGroup group : groups) {
            if (admissionCount) {
                if (group.getAdmissionCount() == null) {
                    return null;
                }
                total += group.getAdmissionCount();
            } else {
                if (group.getEnrollmentCount() == null) {
                    return null;
                }
                total += group.getEnrollmentCount();
            }
        }
        return total;
    }

    private static Comparator<AdmissionGroup> groupTabComparator(Map<Integer, SafetyCalcResult> safetyByGroupId) {
        return (left, right) -> {
            SafetyCalcResult leftSafety = safetyByGroupId.get(left.getId());
            SafetyCalcResult rightSafety = safetyByGroupId.get(right.getId());
            boolean leftRankable = isRankableSafety(leftSafety);
            boolean rightRankable = isRankableSafety(rightSafety);
            if (leftRankable && rightRankable) {
                int bySafety = rightSafety.getSafetyLevel().compareTo(leftSafety.getSafetyLevel());
                if (bySafety != 0) {
                    return bySafety;
                }
            } else if (leftRankable != rightRankable) {
                return leftRankable ? -1 : 1;
            }
            int byCode = compareNullsLast(left.getGroupCode(), right.getGroupCode());
            if (byCode != 0) {
                return byCode;
            }
            return compareNullsLast(left.getId(), right.getId());
        };
    }

    private static boolean isRankableSafety(SafetyCalcResult safety) {
        return safety != null
                && safety.getSafetyLevel() != null
                && !"缺".equals(safety.getLevelShort())
                && !"禁".equals(safety.getLevelShort());
    }

    private static <T extends Comparable<T>> int compareNullsLast(T left, T right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return left.compareTo(right);
    }

    private static void sortUniversityAggregates(List<UniversityAggregate> aggregates, AdmissionGroupSort sort) {
        Comparator<UniversityAggregate> comparator;
        if (sort == AdmissionGroupSort.SAFETY_ASC || sort == AdmissionGroupSort.SAFETY_DESC) {
            comparator = Comparator.comparing((UniversityAggregate aggregate) -> aggregate.safetyForSort,
                            AdmissionSafetyRange.order(sort == AdmissionGroupSort.SAFETY_ASC))
                    .thenComparingInt(aggregate -> aggregate.order);
        } else if (sort.isEnrollmentCountAscending() || sort.isEnrollmentCountDescending()) {
            boolean ascending = sort.isEnrollmentCountAscending();
            Comparator<Long> countOrder = ascending ? Comparator.naturalOrder() : Comparator.reverseOrder();
            comparator = Comparator.comparing((UniversityAggregate aggregate) -> aggregate.enrollmentCountTotal,
                            Comparator.nullsLast(countOrder))
                    .thenComparing(aggregate -> aggregate.safetyForSort,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparingInt(aggregate -> aggregate.order);
        } else if (sort.isRecommendationRate()) {
            boolean ascending = sort == AdmissionGroupSort.RECOMMENDATION_RATE_ASC;
            comparator = Comparator.comparing((UniversityAggregate aggregate) -> aggregate.recommendationRate,
                            AdmissionSafetyRange.order(ascending))
                    .thenComparing(aggregate -> aggregate.safetyForSort,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparingInt(aggregate -> aggregate.order);
        } else {
            comparator = Comparator.comparing((UniversityAggregate aggregate) -> aggregate.safetyForSort,
                            AdmissionSafetyRange.order(true))
                    .thenComparingInt(aggregate -> aggregate.order);
        }
        aggregates.sort(comparator);
    }

    private Map<Integer, AdmissionMajorMatchCount> loadGroupMatchCounts(AdmissionGroupCriteria criteria,
                                                                        List<Integer> groupIds) {
        if (groupIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, AdmissionMajorMatchCount> result = new HashMap<>();
        for (AdmissionMajorMatchCount count : admissionMajorSearchMapper.countGroupMatches(criteria, groupIds)) {
            result.put(count.getGroupId(), count);
        }
        return result;
    }

    private static int toInt(Long value) {
        if (value == null) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, value));
    }

    private record UniversityKey(Long universityId, String fallbackName) {
        static UniversityKey of(AdmissionGroup group) {
            if (group.getUniversityId() != null) {
                return new UniversityKey(group.getUniversityId(), null);
            }
            String name = group.getUniversityName();
            return new UniversityKey(null, name == null ? "" : name.trim());
        }
    }

    private static final class UniversityAggregate {
        private final Long universityId;
        private final List<AdmissionGroup> tabGroups;
        private final AdmissionGroup representativeGroup;
        private final SafetyCalcResult representativeSafety;
        private final boolean rankableSafety;
        private final BigDecimal safetyForSort;
        private final Long admissionCountTotal;
        private final Long enrollmentCountTotal;
        private final BigDecimal recommendationRate;
        private final int order;

        private UniversityAggregate(Long universityId, List<AdmissionGroup> tabGroups,
                                    AdmissionGroup representativeGroup, SafetyCalcResult representativeSafety,
                                    boolean rankableSafety, BigDecimal safetyForSort, Long admissionCountTotal,
                                    Long enrollmentCountTotal, BigDecimal recommendationRate, int order) {
            this.universityId = universityId;
            this.tabGroups = tabGroups;
            this.representativeGroup = representativeGroup;
            this.representativeSafety = representativeSafety;
            this.rankableSafety = rankableSafety;
            this.safetyForSort = safetyForSort;
            this.admissionCountTotal = admissionCountTotal;
            this.enrollmentCountTotal = enrollmentCountTotal;
            this.recommendationRate = recommendationRate;
            this.order = order;
        }
    }

    private AdmissionGroupPageVO buildGroupVO(AdmissionGroup group,
                                               MemberGaokao gaokao,
                                               SafetyCalcResult maxSafety,
                                               Map<Long, University> universities,
                                               SubjectMatchResult matchResult) {
        // 院校属性按 universityId 从批量预取结果中取，院校缺失/下架时为 null
        University university = universities.get(group.getUniversityId());

        return AdmissionGroupPageVO.builder()
                .id(group.getId())
                .sourceYear(group.getYear())
                .admissionCount(group.getAdmissionCount())
                .enrollmentCount(group.getEnrollmentCount())
                .historicalReference(group.getYear() < gaokao.getGaokaoYear())
                .masked(false)
                .safetyLevel(maxSafety.getSafetyLevel())
                .levelShort(maxSafety.getLevelShort())
                .safetyDescription(maxSafety.getSafetyDescription())
                .firstYear(maxSafety.isFirstYear())
                .universityName(group.getUniversityName())
                .universityImageUrl(university != null ? university.getImageUrl() : null)
                .provinceName(university != null ? university.getProvinceName() : null)
                .category(university != null ? university.getCategory() : null)
                .nature(university != null ? university.getNature() : null)
                .educationLevel(university != null ? university.getEducationLevel() : null)
                .recommendationRate(university != null ? university.getRecommendationRate() : null)
                .hasDoctorate(university != null ? university.getHasDoctorate() : null)
                .hasMaster(university != null ? university.getHasMaster() : null)
                .department(university != null ? university.getDepartment() : null)
                .tags(university != null ? university.getTags() : null)
                .famousUnion(university != null ? university.getFamousUnion() : null)
                .cityName(group.getCityName())
                .enrollmentCode(group.getEnrollmentCode())
                .subjectType(group.getSubjectType())
                .groupCode(group.getGroupCode())
                .groupName(group.getGroupName())
                .planType(group.getPlanType())
                .subjects(group.getSubjects())
                .requirementType(group.getRequirementType())
                .description(group.getDescription())
                .majorCount(group.getMajorCount())
                .categoryCount(group.getCategoryCount())
                .subjectMatch(matchResult.isMatch())
                .subjectMatchReason(matchResult.getReason())
                .historyScores(admissionHistory.scores(group.getHistory(), group.getYear()))
                .build();
    }
}
