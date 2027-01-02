package com.haifeng.app.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionMajorSearchPagerTest {
    private static final MemberGaokao ARCHIVE = MemberGaokao.builder().gaokaoYear((short) 2026).build();
    private static final String FP = "search-test";
    private static final AdmissionSafetyRange UNFILTERED = new AdmissionSafetyRange(null, null);

    @Mock private AdmissionMajorSearchMapper searchMapper;
    @Mock private AdmissionMajorScoreMapper majorMapper;
    @Mock private AdmissionGroupMapper groupMapper;
    @Mock private UniversityMapper universityMapper;
    @Mock private ConstraintMatcherService constraintMatcher;
    @Mock private SafetyLevelService safetyService;
    @Mock private GroupSafetyCache cache;
    private SafetyComputeExecutor executor;
    private AdmissionMajorSearchPager pager;

    @BeforeAll
    static void tableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AdmissionMajorScore.class);
        TableInfoHelper.initTableInfo(assistant, AdmissionGroup.class);
        TableInfoHelper.initTableInfo(assistant, University.class);
    }

    @BeforeEach
    void setUp() {
        executor = new SafetyComputeExecutor(1, 1);
        pager = new AdmissionMajorSearchPager(searchMapper, majorMapper, groupMapper, universityMapper,
                constraintMatcher, safetyService, executor, cache, new AdmissionHistory(new ObjectMapper()));
        lenient().when(cache.fingerprint(any(), any(), any())).thenReturn(FP);
    }

    @AfterEach
    void shutdown() {
        executor.shutdown();
    }

    @Test
    void defaultUsesSafetyAscendingAndKeepsMissingLast() {
        AdmissionGroupCriteria criteria = criteria(null);
        when(searchMapper.selectCandidatesByCondition(criteria)).thenReturn(List.of(
                candidate(1, 50), candidate(2, 30), candidate(3, 20), candidate(4, 3), candidate(5, null)));
        when(cache.getMajors(FP, List.of(1, 2, 3, 4, 5))).thenReturn(Map.of(
                1, exact("0.4"), 2, exact("0.4"), 3, exact("0.9"), 4, exact(null), 5, exact("0")));
        detailRows(5);

        IPage<AdmissionMajorSearchPageVO> first = pager.page(criteria, ARCHIVE, UNFILTERED, 1, 2);
        IPage<AdmissionMajorSearchPageVO> second = pager.page(criteria, ARCHIVE, UNFILTERED, 2, 2);
        IPage<AdmissionMajorSearchPageVO> third = pager.page(criteria, ARCHIVE, UNFILTERED, 3, 2);

        assertThat(first.getTotal()).isEqualTo(5);
        assertThat(ids(first)).containsExactly(5, 1);
        assertThat(second.getTotal()).isEqualTo(-1);
        assertThat(ids(second)).containsExactly(2, 3);
        assertThat(ids(third)).containsExactly(4);
        assertThat(first.getRecords().get(0).getEnrollmentCount()).isNull();
        assertThat(first.getRecords().get(0).getAdmissionCount()).isEqualTo(100);
        assertThat(first.getRecords().get(0).getMajor().getHistoryScores().get(0).getAdmissionCount()).isEqualTo(60);
        assertThat(first.getRecords().get(0).getGroupId()).isEqualTo(9);
        assertThat(first.getRecords().get(0).getUniversityId()).isEqualTo(773L);
        assertThat(first.getRecords().get(0).getRecommendationRate()).isEqualByComparingTo("20");
        assertThat(first.getRecords().get(0).getUniversityImageUrl()).isEqualTo("https://cdn.example/logo.png");
        assertThat(first.getRecords().get(0).getUniversityProvinceName()).isEqualTo("辽宁");
        assertThat(first.getRecords().get(0).getGroupSubjectType()).isEqualTo("物理类");
        assertThat(first.getRecords().get(0).getGroupSubjects()).containsExactly("物理", "化学");
        assertThat(first.getRecords().get(0).getGroupRequirementType()).isEqualTo("必选2");
        assertThat(first.getRecords().get(0).getGroupDescription()).isEqualTo("医学类组");
        verify(safetyService, never()).calculateMajorSafety(any(), any(), any(), any(), any(), any());
        verify(searchMapper, never()).countByCondition(any());
    }

    @Test
    void coldLowestValueInSecondChunkAppearsOnFirstPage() {
        AdmissionGroupCriteria criteria = criteria(null);
        int last = 501;
        when(searchMapper.selectCandidatesByCondition(criteria)).thenReturn(IntStream.rangeClosed(1, last)
                .mapToObj(id -> candidate(id, id == last ? null : 5)).toList());
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            AdmissionMajorScore row = call.getArgument(1);
            return safety(row.getId() == last ? "0.1" : "0.4");
        });
        detailRows(last);

        IPage<AdmissionMajorSearchPageVO> page = pager.page(criteria, ARCHIVE, UNFILTERED, 1, 2);

        assertThat(page.getTotal()).isEqualTo(last);
        assertThat(ids(page)).containsExactly(last, 1);
        verify(cache, times(2)).putMajors(eq(FP), any());
    }

    @Test
    void explicitDatabaseSortUsesSqlPageAndCountsOnlyFirstPage() {
        AdmissionGroupCriteria criteria = criteria(AdmissionGroupSort.ENROLLMENT_COUNT_ASC);
        when(searchMapper.selectPageByCondition(criteria, 1, 0)).thenReturn(List.of(candidate(1, 0)));
        when(searchMapper.selectPageByCondition(criteria, 1, 1)).thenReturn(List.of(candidate(2, null)));
        when(searchMapper.countByCondition(criteria)).thenReturn(2L);
        when(cache.getMajors(FP, List.of(1))).thenReturn(Map.of(1, exact(null)));
        when(cache.getMajors(FP, List.of(2))).thenReturn(Map.of(2, exact("0.99")));
        detailRows(2);

        IPage<AdmissionMajorSearchPageVO> first = pager.page(criteria, ARCHIVE, UNFILTERED, 1, 1);
        IPage<AdmissionMajorSearchPageVO> second = pager.page(criteria, ARCHIVE, UNFILTERED, 2, 1);

        assertThat(first.getTotal()).isEqualTo(2);
        assertThat(first.getRecords().get(0).getEnrollmentCount()).isZero();
        assertThat(first.getRecords().get(0).getAdmissionCount()).isEqualTo(100);
        assertThat(second.getTotal()).isEqualTo(-1);
        assertThat(ids(second)).containsExactly(2);
        verify(searchMapper).countByCondition(criteria);
        verify(searchMapper, never()).selectCandidatesByCondition(any());
    }

    @Test
    void rangeFiltersIndividualMajorsBeforeTakingTheDatabaseSortedPage() {
        AdmissionGroupCriteria criteria = criteria(AdmissionGroupSort.RECOMMENDATION_RATE_ASC);
        AdmissionSafetyRange range = new AdmissionSafetyRange(new BigDecimal("0.40"), new BigDecimal("0.80"));
        when(searchMapper.selectCandidatesByCondition(criteria)).thenReturn(List.of(
                candidate(1, 7), candidate(2, 15), candidate(3, 20), candidate(4, 30)));
        when(cache.getMajors(FP, List.of(1, 2, 3, 4))).thenReturn(Map.of(
                1, exact("0.80"), 2, exact("0.60"), 3, exact("0.40"), 4, exact(null)));
        detailRows(4);

        IPage<AdmissionMajorSearchPageVO> first = pager.page(criteria, ARCHIVE, range, 1, 1);
        IPage<AdmissionMajorSearchPageVO> second = pager.page(criteria, ARCHIVE, range, 2, 1);
        IPage<AdmissionMajorSearchPageVO> third = pager.page(criteria, ARCHIVE, range, 3, 1);

        assertThat(ids(first)).containsExactly(2);
        assertThat(ids(second)).containsExactly(3);
        assertThat(second.getTotal()).isEqualTo(2);
        assertThat(third.getRecords()).isEmpty();
        assertThat(third.getTotal()).isEqualTo(2);
        verify(searchMapper, never()).selectPageByCondition(any(), anyInt(), anyLong());
    }

    private void detailRows(int count) {
        when(majorMapper.selectList(any())).thenReturn(IntStream.rangeClosed(1, count)
                .mapToObj(id -> AdmissionMajorScore.builder().id(id).groupId(9)
                        .majorCode("A" + id).majorName("数学")
                        .history(List.of(Map.of("year", 2025, "admissionCount", 60))).build()).toList());
        when(groupMapper.selectList(any())).thenReturn(List.of(AdmissionGroup.builder().id(9).universityId(773L)
                .universityName("示例大学").groupCode("301").groupName("第301组")
                .subjectType("物理类").subjects(List.of("物理", "化学")).requirementType("必选2")
                .description("医学类组").build()));
        when(universityMapper.selectList(any())).thenReturn(List.of(University.builder().id(773L)
                .recommendationRate(new BigDecimal("20")).imageUrl("https://cdn.example/logo.png")
                .provinceName("辽宁").category("医药").nature("公办").educationLevel("本科")
                .hasDoctorate(true).hasMaster(true).department("省属").tags(List.of("保研资格"))
                .famousUnion(List.of("卓越医生")).build()));
    }

    private static AdmissionGroupCriteria criteria(AdmissionGroupSort sort) {
        return AdmissionGroupCriteria.builder().sort(sort).build();
    }

    private static AdmissionMajorSearchCandidate candidate(int id, Integer enrollmentCount) {
        return AdmissionMajorSearchCandidate.builder().id(id).groupId(9).sourceYear((short) 2026)
                .batch("本科批").admissionCount(100).enrollmentCount(enrollmentCount).build();
    }

    private static GroupSafetyCache.CachedSafety exact(String level) {
        return GroupSafetyCache.CachedSafety.exact(safety(level));
    }

    private static SafetyCalcResult safety(String level) {
        return level == null ? SafetyCalcResult.noData()
                : SafetyCalcResult.builder().safetyLevel(new BigDecimal(level)).build();
    }

    private static List<Integer> ids(IPage<AdmissionMajorSearchPageVO> page) {
        return page.getRecords().stream().map(row -> row.getMajor().getId()).toList();
    }
}
