package com.haifeng.app.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorSearchPageVO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorSearchMapper;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorSearchCandidate;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.service.algorithm.matcher.ConstraintMatcherService;
import com.haifeng.common.service.algorithm.safety.SafetyLevelService;
import com.haifeng.common.service.algorithm.safety.dto.SafetyBatchContext;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 专业优先以实际招生明细为分页单位，不展开专业组的分页结果。 */
@Component
@RequiredArgsConstructor
class AdmissionMajorSearchPager {
    private static final int CALCULATION_CHUNK_SIZE = 500;

    private final AdmissionMajorSearchMapper searchMapper;
    private final AdmissionMajorScoreMapper majorMapper;
    private final AdmissionGroupMapper groupMapper;
    private final UniversityMapper universityMapper;
    private final ConstraintMatcherService constraintMatcher;
    private final SafetyLevelService safetyService;
    private final SafetyComputeExecutor executor;
    private final GroupSafetyCache cache;
    private final AdmissionHistory admissionHistory;

    IPage<AdmissionMajorSearchPageVO> page(AdmissionGroupCriteria criteria, MemberGaokao gaokao,
                                           AdmissionSafetyRange range, int page, int size) {
        long offset = (page - 1L) * size;
        AdmissionGroupSort sort = criteria.getSort() == null ? AdmissionGroupSort.SAFETY_ASC : criteria.getSort();
        boolean sortBySafety = sort.isSafety();
        boolean evaluateAll = sortBySafety || range.specified();
        List<AdmissionMajorSearchCandidate> candidates = evaluateAll
                ? searchMapper.selectCandidatesByCondition(criteria)
                : searchMapper.selectPageByCondition(criteria, size, offset);

        Page<AdmissionMajorSearchPageVO> result = new Page<>(page, size);
        boolean reportTotal = page == 1 || range.specified();
        if (candidates.isEmpty() || (evaluateAll && !range.specified() && offset >= candidates.size())) {
            return result.setTotal(reportTotal ? 0 : -1);
        }

        List<RankedMajor> matched = evaluate(candidates, gaokao, range);
        if (sortBySafety) {
            // 稳定排序：SQL 已排好同值顺序（默认先比较明细来源年份的计划招生人数）。
            matched.sort(Comparator.comparing(entry -> entry.safety().getSafetyLevel(),
                    AdmissionSafetyRange.order(sort == AdmissionGroupSort.SAFETY_ASC)));
        }
        if (reportTotal) {
            result.setTotal(evaluateAll ? matched.size() : searchMapper.countByCondition(criteria));
        } else {
            result.setTotal(-1);
        }
        int from = evaluateAll ? (int) Math.min(offset, matched.size()) : 0;
        int to = from + Math.min(size, matched.size() - from);
        return result.setRecords(buildPageRecords(matched.subList(from, to), gaokao.getGaokaoYear()));
    }

    private List<RankedMajor> evaluate(List<AdmissionMajorSearchCandidate> candidates, MemberGaokao gaokao,
                                       AdmissionSafetyRange range) {
        List<String> constraints = constraintMatcher.matchConstraints(gaokao);
        SafetyBatchContext ctx = safetyService.buildBatchContext(gaokao, constraints);
        String fingerprint = cache.fingerprint(gaokao, constraints, ctx);
        List<RankedMajor> matched = new ArrayList<>();
        for (int from = 0; from < candidates.size(); from += CALCULATION_CHUNK_SIZE) {
            List<AdmissionMajorSearchCandidate> chunk = candidates.subList(from,
                    from + Math.min(CALCULATION_CHUNK_SIZE, candidates.size() - from));
            List<Integer> ids = chunk.stream().map(AdmissionMajorSearchCandidate::getId).toList();
            Map<Integer, GroupSafetyCache.CachedSafety> cached = cache.getMajors(fingerprint, ids);
            List<AdmissionMajorSearchCandidate> missing = chunk.stream()
                    .filter(candidate -> !hasExact(cached.get(candidate.getId())))
                    .toList();
            Map<Integer, GroupSafetyCache.CachedSafety> computed = calculateMissing(missing, gaokao, constraints, ctx);
            if (!computed.isEmpty()) {
                cache.putMajors(fingerprint, computed);
            }
            for (AdmissionMajorSearchCandidate candidate : chunk) {
                GroupSafetyCache.CachedSafety entry = cached.get(candidate.getId());
                if (!hasExact(entry)) {
                    entry = computed.get(candidate.getId());
                }
                // 并发删除的明细不再返回。缺安全系数和有值 0 是不同结果。
                if (entry != null && range.includes(entry.result().getSafetyLevel())) {
                    matched.add(new RankedMajor(candidate, entry.result()));
                }
            }
        }
        return matched;
    }

    private boolean hasExact(GroupSafetyCache.CachedSafety entry) {
        return entry != null && entry.exact();
    }

    private Map<Integer, GroupSafetyCache.CachedSafety> calculateMissing(List<AdmissionMajorSearchCandidate> missing,
                   MemberGaokao gaokao, List<String> constraints, SafetyBatchContext ctx) {
        if (missing.isEmpty()) {
            return Map.of();
        }
        List<Integer> ids = missing.stream().map(AdmissionMajorSearchCandidate::getId).toList();
        Map<Integer, AdmissionMajorScore> majors = majorMapper.selectList(new LambdaQueryWrapper<AdmissionMajorScore>()
                .select(AdmissionMajorScore::getId, AdmissionMajorScore::getMajorCode,
                        AdmissionMajorScore::getGroupId, AdmissionMajorScore::getHistory, AdmissionMajorScore::getConstraints)
                .in(AdmissionMajorScore::getId, ids).eq(AdmissionMajorScore::getIsDeleted, false)).stream()
                .collect(Collectors.toMap(AdmissionMajorScore::getId, row -> row));
        List<SafetyCalcResult> results = executor.mapOrdered(missing.size(), index -> {
            AdmissionMajorSearchCandidate candidate = missing.get(index);
            AdmissionMajorScore major = majors.get(candidate.getId());
            if (major == null) {
                return null;
            }
            AdmissionGroup group = AdmissionGroup.builder().id(candidate.getGroupId())
                    .year(candidate.getSourceYear()).batch(candidate.getBatch()).build();
            return safetyService.calculateMajorSafety(gaokao, major, group,
                    admissionHistory.forSafety(major, candidate.getSourceYear()), constraints, ctx);
        });
        Map<Integer, GroupSafetyCache.CachedSafety> computed = new HashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            SafetyCalcResult safety = results.get(i);
            if (safety != null) {
                computed.put(ids.get(i), GroupSafetyCache.CachedSafety.exact(safety));
            }
        }
        return computed;
    }

    private List<AdmissionMajorSearchPageVO> buildPageRecords(List<RankedMajor> page, short targetYear) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Integer> majorIds = page.stream().map(row -> row.candidate().getId()).toList();
        Map<Integer, AdmissionMajorScore> majors = majorMapper.selectList(new LambdaQueryWrapper<AdmissionMajorScore>()
                .in(AdmissionMajorScore::getId, majorIds).eq(AdmissionMajorScore::getIsDeleted, false)).stream()
                .collect(Collectors.toMap(AdmissionMajorScore::getId, row -> row));
        List<Integer> groupIds = page.stream().map(row -> row.candidate().getGroupId()).distinct().toList();
        Map<Integer, AdmissionGroup> groups = groupMapper.selectList(new LambdaQueryWrapper<AdmissionGroup>()
                .select(AdmissionGroup::getId, AdmissionGroup::getUniversityId, AdmissionGroup::getUniversityName,
                        AdmissionGroup::getCityName, AdmissionGroup::getGroupCode, AdmissionGroup::getGroupName,
                        AdmissionGroup::getPlanType, AdmissionGroup::getEnrollmentCode,
                        AdmissionGroup::getSubjectType, AdmissionGroup::getSubjects,
                        AdmissionGroup::getRequirementType, AdmissionGroup::getDescription)
                .in(AdmissionGroup::getId, groupIds).eq(AdmissionGroup::getIsDeleted, false)).stream()
                .collect(Collectors.toMap(AdmissionGroup::getId, row -> row));
        Map<Long, University> universities = loadUniversities(groups);
        List<AdmissionMajorSearchPageVO> records = new ArrayList<>(page.size());
        for (RankedMajor ranked : page) {
            AdmissionMajorSearchCandidate candidate = ranked.candidate();
            AdmissionMajorScore major = majors.get(candidate.getId());
            AdmissionGroup group = groups.get(candidate.getGroupId());
            if (major == null || group == null) {
                continue;
            }
            University university = universities.get(group.getUniversityId());
            records.add(AdmissionMajorSearchPageVO.builder()
                    .major(admissionHistory.majorView(major, ranked.safety(), candidate.getSourceYear()))
                    .groupId(group.getId())
                    .universityId(group.getUniversityId())
                    .universityName(group.getUniversityName())
                    .universityImageUrl(university == null ? null : university.getImageUrl())
                    .universityProvinceName(university == null ? null : university.getProvinceName())
                    .universityCityName(university == null ? null : university.getCityName())
                    .universityCategory(university == null ? null : university.getCategory())
                    .universityNature(university == null ? null : university.getNature())
                    .universityEducationLevel(university == null ? null : university.getEducationLevel())
                    .universityHasDoctorate(university == null ? null : university.getHasDoctorate())
                    .universityHasMaster(university == null ? null : university.getHasMaster())
                    .universityDepartment(university == null ? null : university.getDepartment())
                    .universityTags(university == null ? null : university.getTags())
                    .universityFamousUnion(university == null ? null : university.getFamousUnion())
                    .recommendationRate(university == null ? null : university.getRecommendationRate())
                    .cityName(group.getCityName())
                    .groupCode(group.getGroupCode())
                    .groupName(group.getGroupName())
                    .groupSubjectType(group.getSubjectType())
                    .groupSubjects(group.getSubjects())
                    .groupRequirementType(group.getRequirementType())
                    .groupDescription(group.getDescription())
                    .planType(group.getPlanType())
                    .enrollmentCode(group.getEnrollmentCode())
                    .batch(candidate.getBatch())
                    .sourceYear(candidate.getSourceYear())
                    .historicalReference(candidate.getSourceYear() < targetYear)
                    .admissionCount(candidate.getAdmissionCount())
                    .enrollmentCount(candidate.getEnrollmentCount())
                    .build());
        }
        return records;
    }

    private Map<Long, University> loadUniversities(Map<Integer, AdmissionGroup> groups) {
        List<Long> ids = groups.values().stream().map(AdmissionGroup::getUniversityId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return universityMapper.selectList(new LambdaQueryWrapper<University>()
                .select(University::getId, University::getImageUrl, University::getProvinceName,
                        University::getCityName, University::getCategory, University::getNature,
                        University::getEducationLevel, University::getRecommendationRate,
                        University::getHasDoctorate, University::getHasMaster, University::getDepartment,
                        University::getTags, University::getFamousUnion)
                .in(University::getId, ids).eq(University::getStatus, 1)).stream()
                .collect(Collectors.toMap(University::getId, row -> row));
    }

    private record RankedMajor(AdmissionMajorSearchCandidate candidate, SafetyCalcResult safety) {
    }
}
