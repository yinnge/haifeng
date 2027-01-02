package com.haifeng.app.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionUniversityGroupMajorQueryDTO;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupMajorsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityPageVO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorSearchMapper;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorMatchCount;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorMatchFlag;
import com.haifeng.common.mapper.university.SubjectEvaluationMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.service.algorithm.matcher.ConstraintMatcherService;
import com.haifeng.common.service.algorithm.matcher.SubjectMatcher;
import com.haifeng.common.service.algorithm.safety.SafetyLevelService;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionQueryServiceImplTest {

    /** 批次字典解析结果：测试里固定只命中「本科批」 */
    private static final String BATCH_ALIASES = "{本科批}";
    private static final String FINGERPRINT = "fp";

    /**
     * 纯单元测试没有 MyBatis 上下文，LambdaQueryWrapper 解析列名依赖的 TableInfo 静态缓存为空，
     * 这里手工初始化，避免 "can not find lambda cache for this entity" 让用例整片红。
     */
    @BeforeAll
    static void initTableInfoCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AdmissionGroup.class);
        TableInfoHelper.initTableInfo(assistant, AdmissionMajorScore.class);
        TableInfoHelper.initTableInfo(assistant, University.class);
    }

    @Mock private GuestArchiveResolver archiveResolver;
    @Mock private AdmissionGroupMapper groupMapper;
    @Mock private AdmissionMajorScoreMapper majorMapper;
    @Mock private AdmissionMajorSearchMapper majorSearchMapper;
    @Mock private UniversityMapper universityMapper;
    @Mock private com.haifeng.common.mapper.user.MemberFavoriteMapper memberFavoriteMapper;
    @Mock private SafetyLevelService safetyService;
    @Mock private ConstraintMatcherService constraintMatcher;
    @Mock private BatchAliasResolver batchAliasResolver;
    @Mock private GroupSafetyCache groupSafetyCache;
    @Mock private SafetyComputeLock safetyComputeLock;
    @Mock private AdmissionMajorSearchPager majorSearchPager;
    @Mock private AdmissionConstraintFilters constraintFilters;
    @Mock private com.haifeng.common.mapper.algorithm.PlanTypeDictMapper planTypeDictMapper;
    @Mock private AdmissionGroupConfigService admissionGroupConfigService;
    @Mock private SubjectEvaluationMapper subjectEvaluationMapper;
    @Mock private com.haifeng.common.service.algorithm.ProvinceReformService provinceReformService;

    /** 用单线程执行器：走串行分支，避免单测里出现异步时序问题 */
    private SafetyComputeExecutor computeExecutor;
    private AdmissionQueryServiceImpl service;
    private AdmissionGroupQueryDTO dto;

    @BeforeEach
    void setUp() {
        computeExecutor = new SafetyComputeExecutor(1, 1);
        SubjectMatcher subjectMatcher = new SubjectMatcher();
        service = new AdmissionQueryServiceImpl(archiveResolver, groupMapper, majorMapper, majorSearchMapper,
                universityMapper, memberFavoriteMapper, subjectMatcher, safetyService,
                constraintMatcher, batchAliasResolver, groupSafetyCache, computeExecutor,
                safetyComputeLock, new AdmissionHistory(new ObjectMapper()), majorSearchPager,
                new AdmissionSubjectFilters(subjectMatcher, provinceReformService),
                constraintFilters, new AdmissionPlanTypeFilters(planTypeDictMapper),
                admissionGroupConfigService, subjectEvaluationMapper, provinceReformService);
        lenient().when(provinceReformService.getSubjectPool(any()))
                .thenReturn(com.haifeng.common.service.algorithm.ProvinceReformService.DEFAULT_SUBJECT_POOL);
        lenient().when(admissionGroupConfigService.get())
                .thenReturn(new AdmissionGroupConfigService.Snapshot((short) 2026, "第四轮"));
        dto = new AdmissionGroupQueryDTO();
        dto.setBatch("本科批");
        dto.setPage(1);
        dto.setSize(10);
        lenient().when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("山西")
                .gaokaoYear((short) 2026).score(534).reformModel("3+1+2").subjectType("物理")
                .secondSubjectType("化学").thirdSubjectType("生物").build());
        lenient().when(batchAliasResolver.resolve("山西", "本科批")).thenReturn(List.of("本科批"));
        lenient().when(groupSafetyCache.fingerprint(any(), any(), any())).thenReturn(FINGERPRINT);
        lenient().when(safetyComputeLock.tryAcquire(any())).thenReturn("token");
    }

    @AfterEach
    void tearDown() {
        computeExecutor.shutdown();
    }

    @Test
    void returnsCurrentAndHistoricalCatalogRowsInTheSamePage() {
        dto.setSort(AdmissionGroupSort.ENROLLMENT_COUNT_DESC);
        when(groupMapper.selectPageByCondition(criteria(dto.getSort()), 10, 0L))
                .thenReturn(List.of(group(1, 2026), group(2, 2025), group(3, 2024)));
        when(groupMapper.countByCondition(criteria(dto.getSort()))).thenReturn(3L);

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(3);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getSourceYear)
                .containsExactly((short) 2026, (short) 2025, (short) 2024);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getHistoricalReference)
                .containsExactly(false, true, true);
        assertThat(result.getRecords()).allMatch(AdmissionGroupPageVO::getSubjectMatch);
    }

    @Test
    void skipsCountOnLaterPages() {
        dto.setPage(2);
        dto.setSort(AdmissionGroupSort.ENROLLMENT_COUNT_ASC);
        when(groupMapper.selectPageByCondition(criteria(dto.getSort()), 10, 10L))
                .thenReturn(List.of(group(1, 2026)));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        // -1 = 本次未统计，前端沿用首页 total
        assertThat(result.getTotal()).isEqualTo(-1);
        assertThat(result.getRecords()).hasSize(1);
    }

    @Test
    void searchesTheSameFiveYearsBeforeApplyingSafetyFilter() {
        dto.setMinSafetyLevel(new BigDecimal("0.40"));
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(2, 2025), candidate(3, 2024)));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(2, 3))).thenReturn(new HashMap<>());
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().groupId(2).build(), AdmissionMajorScore.builder().groupId(3).build()));
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(SafetyCalcResult.builder().safetyLevel(new BigDecimal("0.50")).build());
        when(groupMapper.selectList(any())).thenReturn(List.of(group(2, 2025), group(3, 2024)));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getSourceYear)
                .containsExactly((short) 2025, (short) 2024);
    }

    @Test
    void prunesByUpperBoundAndCachesLowerBound() {
        dto.setMinSafetyLevel(new BigDecimal("0.70"));
        dto.setMaxSafetyLevel(new BigDecimal("0.85"));
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(1, 2026)));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1))).thenReturn(new HashMap<>());
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().groupId(1).build(),
                AdmissionMajorScore.builder().groupId(1).build()));
        // 两个专业都算到 0.90：第一个就已越过上界 0.85 → 第二个不用算
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(SafetyCalcResult.builder().safetyLevel(new BigDecimal("0.90")).build());

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isZero();
        assertThat(result.getRecords()).isEmpty();
        // 剪枝：整组只算了一个专业
        verify(safetyService, times(1)).calculateMajorSafety(any(), any(), any(), any(), any(), any());
        // 剪枝结果只能作为"下界"入缓存
        ArgumentCaptor<Map<Integer, GroupSafetyCache.CachedSafety>> captor = cacheCaptor();
        verify(groupSafetyCache).putAll(eq(FINGERPRINT), captor.capture());
        assertThat(captor.getValue().get(1).exact()).isFalse();
        assertThat(captor.getValue().get(1).result().getSafetyLevel()).isEqualByComparingTo("0.90");
    }

    @Test
    void excludesByCachedLowerBoundWithoutRecompute() {
        dto.setMinSafetyLevel(new BigDecimal("0.70"));
        dto.setMaxSafetyLevel(new BigDecimal("0.85"));
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(1, 2026)));
        // 缓存里是下界 0.90 ≥ 上界 0.85 → 必然不匹配，不需要重算
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1))).thenReturn(Map.of(
                1, GroupSafetyCache.CachedSafety.lowerBound(
                        SafetyCalcResult.builder().safetyLevel(new BigDecimal("0.90")).build())));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isZero();
        verify(safetyService, never()).calculateMajorSafety(any(), any(), any(), any(), any(), any());
        verify(majorMapper, never()).selectList(any());
        verify(groupSafetyCache, never()).putAll(any(), any());
    }

    @Test
    void usesExactCachedValueWithoutRecompute() {
        dto.setMinSafetyLevel(new BigDecimal("0.70"));
        dto.setMaxSafetyLevel(new BigDecimal("0.85"));
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(1, 2026)));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1))).thenReturn(Map.of(
                1, GroupSafetyCache.CachedSafety.exact(
                        SafetyCalcResult.builder().safetyLevel(new BigDecimal("0.80"))
                                .levelShort("保").build())));
        when(groupMapper.selectList(any())).thenReturn(List.of(group(1, 2026)));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getLevelShort).containsExactly("保");
        verify(safetyService, never()).calculateMajorSafety(any(), any(), any(), any(), any(), any());
        verify(majorMapper, never()).selectList(any());
    }

    @Test
    void fillsUniversityImageUrlForCurrentPage() {
        AdmissionGroup group = AdmissionGroup.builder().id(1).year((short) 2026).province("山西")
                .universityId(100L).subjects(List.of("理科")).requirementType("不限").admissionCount(0).build();
        dto.setSort(AdmissionGroupSort.ENROLLMENT_COUNT_DESC);
        when(groupMapper.selectPageByCondition(criteria(dto.getSort()), 10, 0L))
                .thenReturn(List.of(group));
        when(groupMapper.countByCondition(criteria(dto.getSort()))).thenReturn(1L);
        when(universityMapper.selectList(any())).thenReturn(List.of(
                University.builder().id(100L).imageUrl("https://cdn.example/logo.png")
                        .provinceName("北京").category("综合").nature("公办").educationLevel("本科")
                        .recommendationRate(new BigDecimal("15.50"))
                        .hasDoctorate(true).hasMaster(true).department("教育部")
                        .tags(List.of("985", "211")).famousUnion(List.of("C9", "华东五校"))
                        .build()));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getUniversityImageUrl)
                .containsExactly("https://cdn.example/logo.png");
        AdmissionGroupPageVO vo = result.getRecords().get(0);
        assertThat(vo.getProvinceName()).isEqualTo("北京");
        assertThat(vo.getCategory()).isEqualTo("综合");
        assertThat(vo.getNature()).isEqualTo("公办");
        assertThat(vo.getEducationLevel()).isEqualTo("本科");
        assertThat(vo.getAdmissionCount()).isZero();
        assertThat(vo.getRecommendationRate()).isEqualByComparingTo(new BigDecimal("15.50"));
        assertThat(vo.getHasDoctorate()).isTrue();
        assertThat(vo.getHasMaster()).isTrue();
        assertThat(vo.getDepartment()).isEqualTo("教育部");
        assertThat(vo.getTags()).containsExactly("985", "211");
        assertThat(vo.getFamousUnion()).containsExactly("C9", "华东五校");
    }

    @Test
    void sortsDefaultAcrossPagesAndKeepsZeroBeforeMissing() {
        List<Integer> ids = IntStream.rangeClosed(1, 12).boxed().toList();
        when(groupMapper.selectCandidatesByCondition(criteria(null)))
                .thenReturn(ids.stream().map(id -> candidate(id, 2026)).toList());
        Map<Integer, GroupSafetyCache.CachedSafety> cached = new HashMap<>();
        ids.forEach(id -> cached.put(id, exact("0.50")));
        cached.put(9, exact(null));
        cached.put(10, exact("0"));
        cached.put(11, exact("0.80"));
        when(groupSafetyCache.getAll(FINGERPRINT, ids)).thenReturn(cached);
        when(groupMapper.selectList(any())).thenReturn(ids.stream().map(id -> group(id, 2026)).toList());

        IPage<AdmissionGroupPageVO> first = service.pageGroups(dto);
        dto.setPage(2);
        IPage<AdmissionGroupPageVO> second = service.pageGroups(dto);

        assertThat(first.getTotal()).isEqualTo(12);
        assertThat(first.getRecords()).extracting(AdmissionGroupPageVO::getId)
                .containsExactly(10, 1, 2, 3, 4, 5, 6, 7, 8, 12);
        assertThat(second.getRecords()).extracting(AdmissionGroupPageVO::getId).containsExactly(11, 9);
        assertThat(second.getTotal()).isEqualTo(-1);
        verify(groupMapper, never()).selectPageByCondition(any(), eq(10), anyLong());
        verify(groupMapper, never()).countByCondition(any());
        verify(safetyComputeLock, never()).tryAcquire(any());
    }

    @Test
    void coldQueryComputesGroupMaxAndSortsAcrossCalculationChunks() {
        int last = 1501;
        List<Integer> ids = IntStream.rangeClosed(1, last).boxed().toList();
        when(groupMapper.selectCandidatesByCondition(criteria(null)))
                .thenReturn(ids.stream().map(id -> candidate(id, 2026)).toList());
        when(groupSafetyCache.getAll(FINGERPRINT, ids)).thenReturn(Map.of());
        when(majorMapper.selectList(any())).thenReturn(List.of(), List.of(), List.of(), List.of(
                AdmissionMajorScore.builder().groupId(last).build(),
                AdmissionMajorScore.builder().groupId(last).build()));
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(safety("0.40"), safety("0.80"));
        when(groupMapper.selectList(any())).thenReturn(ids.stream().map(id -> group(id, 2026)).toList());

        IPage<AdmissionGroupPageVO> first = service.pageGroups(dto);

        assertThat(first.getTotal()).isEqualTo(last);
        assertThat(first.getRecords()).extracting(AdmissionGroupPageVO::getId)
                .containsExactly(last, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(first.getRecords().get(0).getSafetyLevel()).isEqualByComparingTo("0.80");
        verify(majorMapper, times(4)).selectList(any());
    }

    @Test
    void recomputesLowerBoundBeforeAscendingSafetySort() {
        dto.setSort(AdmissionGroupSort.SAFETY_ASC);
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(1, 2026), candidate(2, 2026), candidate(3, 2026)));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1, 2, 3))).thenReturn(Map.of(
                1, GroupSafetyCache.CachedSafety.lowerBound(safety("0.20")),
                2, exact("0.50"), 3, exact(null)));
        when(majorMapper.selectList(any())).thenReturn(List.of(AdmissionMajorScore.builder().groupId(1).build()));
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any())).thenReturn(safety("0.70"));
        when(groupMapper.selectList(any())).thenReturn(List.of(group(1, 2026), group(2, 2026), group(3, 2026)));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getId).containsExactly(2, 1, 3);
        assertThat(result.getTotal()).isEqualTo(3);
    }

    @Test
    void respectsDatabaseSortAfterApplyingSafetyRange() {
        dto.setSort(AdmissionGroupSort.RECOMMENDATION_RATE_DESC);
        dto.setMinSafetyLevel(new BigDecimal("0.40"));
        when(groupMapper.selectCandidatesByCondition(criteria(dto.getSort())))
                .thenReturn(List.of(candidate(2, 2026), candidate(1, 2026), candidate(3, 2026)));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(2, 1, 3))).thenReturn(Map.of(
                2, exact("0.20"), 1, exact("0.50"), 3, exact("0.70")));
        when(groupMapper.selectList(any())).thenReturn(List.of(group(3, 2026), group(1, 2026)));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getId).containsExactly(1, 3);
        assertThat(result.getTotal()).isEqualTo(2);
    }

    @Test
    void sortsAllMatchingMajorsBeforePaginating() {
        AdmissionMajorQueryDTO majorDto = new AdmissionMajorQueryDTO();
        majorDto.setGroupId(1);
        majorDto.setPage(1);
        majorDto.setSize(10);
        when(groupMapper.selectById(1)).thenReturn(group(1, 2026));
        when(majorMapper.selectList(any())).thenReturn(IntStream.rangeClosed(1, 12)
                .mapToObj(id -> AdmissionMajorScore.builder().id(id).groupId(1)
                        .majorCode(Integer.toString(100 - id)).tuition(id == 12 ? 0 : null).build()).toList());
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            AdmissionMajorScore major = call.getArgument(1);
            return switch (major.getId()) {
                case 9 -> safety(null);
                case 10 -> safety("0");
                case 12 -> safety("0.90");
                default -> safety("0.40");
            };
        });

        IPage<AdmissionMajorPageVO> first = service.pageMajors(majorDto);
        majorDto.setPage(2);
        IPage<AdmissionMajorPageVO> second = service.pageMajors(majorDto);

        assertThat(first.getTotal()).isEqualTo(12);
        assertThat(first.getRecords()).extracting(AdmissionMajorPageVO::getId)
                .containsExactly(12, 11, 8, 7, 6, 5, 4, 3, 2, 1);
        assertThat(first.getRecords().get(0).getTuition()).isZero();
        assertThat(first.getRecords().get(1).getTuition()).isNull();
        assertThat(second.getRecords()).extracting(AdmissionMajorPageVO::getId).containsExactly(10, 9);
        assertThat(second.getTotal()).isEqualTo(12);
    }

    private static AdmissionGroupCriteria criteria(AdmissionGroupSort sort) {
        AdmissionGroupSort effectiveSort = sort == null ? AdmissionGroupSort.SAFETY_ASC : sort;
        return AdmissionGroupCriteria.builder().province("山西").batchAliases(BATCH_ALIASES)
                .startYear((short) 2022).endYear((short) 2026)
                .subjectCategories(List.of("物理类", "不分文理"))
                .userSubjects("{物理,化学,生物,理科}")
                .groupSubjects("{物理,化学,生物,政治,历史,地理,技术}").sort(effectiveSort)
                .requiredSubjects(List.of())
                .planTypes(List.of()).build();
    }

    private static GroupSafetyCache.CachedSafety exact(String level) {
        return GroupSafetyCache.CachedSafety.exact(safety(level));
    }

    private static SafetyCalcResult safety(String level) {
        return level == null ? SafetyCalcResult.insufficient("缺失")
                : SafetyCalcResult.builder().safetyLevel(new BigDecimal(level)).build();
    }

    @Test
    void selectsGroupsByCatalogButStillCalculatesFromAllTheirMajors() {
        dto.setCatalogMajorIds(List.of(42L, 43L));
        AdmissionGroup full = group(1, 2026);
        full.setAdmissionCount(80);
        full.setEnrollmentCount(120L);
        when(groupMapper.selectCandidatesByCondition(any())).thenAnswer(call -> {
            AdmissionGroupCriteria criteria = call.getArgument(0);
            assertThat(criteria.getCatalogMajorIds()).containsExactly(42L, 43L);
            return List.of(candidate(1, 2026));
        });
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1))).thenReturn(Map.of());
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().id(101).groupId(1).build(),
                AdmissionMajorScore.builder().id(102).groupId(1).build()));
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(safety("0.40"), safety("0.80"));
        when(groupMapper.selectList(any())).thenReturn(List.of(full));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).singleElement().satisfies(record -> {
            assertThat(record.getAdmissionCount()).isEqualTo(80);
            assertThat(record.getEnrollmentCount()).isEqualTo(120L);
            assertThat(record.getSafetyLevel()).isEqualByComparingTo("0.80");
        });
    }

    @Test
    void majorSearchReceivesTheSameCatalogAndAdmissionCriteria() {
        dto.setCatalogMajorIds(List.of(42L, 43L));
        dto.setUniversityName("大学");
        dto.setRequiredSubjects(List.of("化学", "生物"));
        dto.setMinTuition(0);
        dto.setMaxTuition(5500);
        dto.setMaxSafetyLevel(new BigDecimal("0.8"));
        dto.setSort(AdmissionGroupSort.SAFETY_ASC);
        ArgumentCaptor<AdmissionGroupCriteria> criteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);

        service.searchMajors(dto);

        verify(majorSearchPager).page(criteria.capture(), any(),
                eq(new AdmissionSafetyRange(null, new BigDecimal("0.8"))), eq(1), eq(10));
        assertThat(criteria.getValue().getCatalogMajorIds()).containsExactly(42L, 43L);
        assertThat(criteria.getValue().getUniversityName()).isEqualTo("大学");
        assertThat(criteria.getValue().getProvince()).isEqualTo("山西");
        assertThat(criteria.getValue().getBatchAliases()).isEqualTo(BATCH_ALIASES);
        assertThat(criteria.getValue().getSort()).isEqualTo(AdmissionGroupSort.SAFETY_ASC);
        assertThat(criteria.getValue().getRequiredSubjects()).containsExactly("化学", "生物");
        assertThat(criteria.getValue().getMinTuition()).isZero();
        assertThat(criteria.getValue().getMaxTuition()).isEqualTo(5500);
    }

    @Test
    void bothModesUseOneConfigurationSnapshotForYearAndEvaluationRound() {
        when(admissionGroupConfigService.get()).thenReturn(
                new AdmissionGroupConfigService.Snapshot((short) 2027, "第五轮"),
                new AdmissionGroupConfigService.Snapshot((short) 2028, "第六轮"));
        dto.setEvaluationGrades(List.of("A+", "B-"));
        ArgumentCaptor<AdmissionGroupCriteria> groupCriteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);
        ArgumentCaptor<AdmissionGroupCriteria> majorCriteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);

        service.pageGroups(dto);
        service.searchMajors(dto);

        verify(admissionGroupConfigService, times(2)).get();
        verify(archiveResolver).resolve(dto, (short) 2027);
        verify(archiveResolver).resolve(dto, (short) 2028);
        verify(groupMapper).selectCandidatesByCondition(groupCriteria.capture());
        verify(majorSearchPager).page(majorCriteria.capture(), any(), any(), eq(1), eq(10));
        assertThat(groupCriteria.getValue().getStartYear()).isEqualTo((short) 2023);
        assertThat(groupCriteria.getValue().getEndYear()).isEqualTo((short) 2027);
        assertThat(groupCriteria.getValue().getEvaluationRound()).isEqualTo("第五轮");
        assertThat(groupCriteria.getValue().getEvaluationGrades()).containsExactly("A+", "B-");
        assertThat(majorCriteria.getValue().getStartYear()).isEqualTo((short) 2024);
        assertThat(majorCriteria.getValue().getEndYear()).isEqualTo((short) 2028);
        assertThat(majorCriteria.getValue().getEvaluationRound()).isEqualTo("第六轮");
        assertThat(majorCriteria.getValue().getEvaluationGrades()).containsExactly("A+", "B-");
    }

    @Test
    void evaluationOptionsUseOnlyConfiguredRoundAndSortPublishedGrades() {
        when(admissionGroupConfigService.get()).thenReturn(
                new AdmissionGroupConfigService.Snapshot((short) 2026, "第四轮"),
                new AdmissionGroupConfigService.Snapshot((short) 2026, "第五轮"));
        when(subjectEvaluationMapper.selectAdmissionGrades("第四轮")).thenReturn(List.of("C-", "A", "A+", "B-"));
        when(subjectEvaluationMapper.selectAdmissionGrades("第五轮")).thenReturn(List.of());

        var fourthRound = service.subjectEvaluationOptions();
        var fifthRound = service.subjectEvaluationOptions();

        assertThat(fourthRound.evaluationRound()).isEqualTo("第四轮");
        assertThat(fourthRound.evaluationGrades()).containsExactly("A+", "A", "B-", "C-");
        assertThat(fifthRound.evaluationRound()).isEqualTo("第五轮");
        assertThat(fifthRound.evaluationGrades()).isEmpty();
        verify(subjectEvaluationMapper).selectAdmissionGrades("第四轮");
        verify(subjectEvaluationMapper).selectAdmissionGrades("第五轮");
    }

    @Test
    void resolvesCategoryAndOnlyKnownSubjectsForEachReformModel() {
        ArgumentCaptor<AdmissionGroupCriteria> criteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);

        when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("山西")
                .gaokaoYear((short) 2026).score(534).reformModel("3+1+2").subjectType("历史").build());
        service.searchMajors(dto);
        when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("浙江")
                .gaokaoYear((short) 2026).score(600).reformModel("3+3").subjectType("化学").build());
        service.searchMajors(dto);
        when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("西藏")
                .gaokaoYear((short) 2026).score(500).reformModel("传统文理").subjectType("文科").build());
        service.searchMajors(dto);

        verify(majorSearchPager, times(3)).page(criteria.capture(), any(), any(), eq(1), eq(10));
        assertThat(criteria.getAllValues()).extracting(AdmissionGroupCriteria::getSubjectCategories)
                .containsExactly(List.of("历史类", "不分文理"), List.of("不分文理"), List.of("文科", "不分文理"));
        assertThat(criteria.getAllValues()).extracting(AdmissionGroupCriteria::getUserSubjects)
                .containsExactly("{历史}", "{化学}", "{历史,政治,地理,文科}");
        // 科目池统一 7 门含「技术」，全省份适用
        assertThat(criteria.getAllValues()).extracting(AdmissionGroupCriteria::getGroupSubjects)
                .containsExactly("{物理,化学,生物,政治,历史,地理,技术}",
                        "{物理,化学,生物,政治,历史,地理,技术}",
                        "{物理,化学,生物,政治,历史,地理,技术}");
    }

    @Test
    void pageMajorsHidesGroupWhoseSubjectRequirementDoesNotMatch() {
        AdmissionMajorQueryDTO majorDto = new AdmissionMajorQueryDTO();
        majorDto.setGroupId(1);
        majorDto.setPage(1);
        majorDto.setSize(10);
        AdmissionGroup group = group(1, 2026);
        group.setSubjectType("物理类");
        when(groupMapper.selectById(1)).thenReturn(group);
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().id(1).groupId(1).majorCode("A1")
                        .subjects(List.of("政治")).requirementType("必选1").build()));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.pageMajors(majorDto))
                .isInstanceOf(com.haifeng.common.exception.BusinessException.class);
    }

    @Test
    void pageMajorsAllowsThreePlusThreeUnifiedGroupWithMatchingTechnologyRequirement() {
        AdmissionMajorQueryDTO majorDto = new AdmissionMajorQueryDTO();
        majorDto.setGroupId(1);
        majorDto.setPage(1);
        majorDto.setSize(10);
        when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("浙江")
                .gaokaoYear((short) 2026).score(600).reformModel("3+3").subjectType("化学")
                .secondSubjectType("生物").thirdSubjectType("技术").build());
        AdmissionGroup group = group(1, 2026);
        group.setProvince("浙江");
        group.setSubjectType("不分文理");
        when(groupMapper.selectById(1)).thenReturn(group);
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().id(1).groupId(1).majorCode("A1")
                        .subjects(List.of("化学", "技术")).requirementType("必选2").build()));
        when(constraintMatcher.matchConstraints(any(MemberGaokao.class))).thenReturn(List.of());
        when(safetyService.buildBatchContext(any(MemberGaokao.class), any())).thenReturn(null);
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(safety("0.5"));

        assertThat(service.pageMajors(majorDto).getTotal()).isEqualTo(1);
    }

    @Test
    void defaultSortFallsBackToSafetyAscendingForBothModes() {
        ArgumentCaptor<AdmissionGroupCriteria> groupCriteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);
        ArgumentCaptor<AdmissionGroupCriteria> majorCriteria = ArgumentCaptor.forClass(AdmissionGroupCriteria.class);

        service.pageGroups(dto);
        service.searchMajors(dto);

        verify(groupMapper).selectCandidatesByCondition(groupCriteria.capture());
        verify(majorSearchPager).page(majorCriteria.capture(), any(), any(), eq(1), eq(10));
        assertThat(groupCriteria.getValue().getSort()).isEqualTo(AdmissionGroupSort.SAFETY_ASC);
        assertThat(majorCriteria.getValue().getSort()).isEqualTo(AdmissionGroupSort.SAFETY_ASC);
    }

    @Test
    void groupQueryDoesNotSearchWhenCategoryCannotBeDetermined() {
        when(archiveResolver.resolve(any(), anyShort())).thenReturn(MemberGaokao.builder().gaokaoProvince("山西")
                .gaokaoYear((short) 2026).score(534).reformModel("3+1+2").secondSubjectType("化学").build());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.pageGroups(dto))
                .isInstanceOf(com.haifeng.common.exception.BusinessException.class)
                .hasMessageContaining("补全高考档案");
        verify(groupMapper, never()).selectCandidatesByCondition(any());
    }

    @Test
    void pageMajorsHidesGroupOfAnotherSubjectCategory() {
        AdmissionMajorQueryDTO majorDto = new AdmissionMajorQueryDTO();
        majorDto.setGroupId(1);
        majorDto.setPage(1);
        majorDto.setSize(10);
        AdmissionGroup historyGroup = group(1, 2026);
        historyGroup.setSubjectType("历史类");
        when(groupMapper.selectById(1)).thenReturn(historyGroup);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.pageMajors(majorDto))
                .isInstanceOf(com.haifeng.common.exception.BusinessException.class);
        verify(majorMapper, never()).selectList(any());
    }

    @Test
    void unifiedGroupIsVisibleToEveryCategoryAndExposesSubjectType() {
        AdmissionGroup unified = group(1, 2026);
        unified.setSubjectType("不分文理");
        unified.setSubjects(List.of());
        dto.setSort(AdmissionGroupSort.ENROLLMENT_COUNT_DESC);
        when(groupMapper.selectPageByCondition(criteria(dto.getSort()), 10, 0L)).thenReturn(List.of(unified));
        when(groupMapper.countByCondition(criteria(dto.getSort()))).thenReturn(1L);

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getRecords()).singleElement().satisfies(vo -> {
            assertThat(vo.getSubjectType()).isEqualTo("不分文理");
            assertThat(vo.getSubjectMatch()).isTrue();
        });
    }

    @Test
    void pageUniversitiesAggregatesMatchedGroupsAndUsesRepresentativeForScores() {
        dto.setMinSafetyLevel(new BigDecimal("0.40"));
        AdmissionGroup s1 = universitySummary(1, 100L, "甲大学", "302", 10, 20L);
        AdmissionGroup s2 = universitySummary(2, 100L, "甲大学", "301", 15, 30L);
        AdmissionGroup s3 = universitySummary(3, 200L, "乙大学", "101", null, 10L);
        AdmissionGroup s4 = universitySummary(4, 300L, "丙大学", "001", 5, 5L);
        when(groupMapper.selectCandidatesByCondition(any())).thenReturn(List.of(
                candidate(1, 2026), candidate(2, 2026), candidate(3, 2026), candidate(4, 2026)));
        when(groupMapper.selectList(any())).thenReturn(
                List.of(s1, s2, s3, s4),
                List.of(fullGroup(3, 200L, "乙大学", "101", null),
                        fullGroup(2, 100L, "甲大学", "301", null),
                        fullGroup(1, 100L, "甲大学", "302", List.of(Map.of(
                                "year", 2025, "minScore", 600, "admissionCount", 6, "enrollmentCount", 8)))));
        when(universityMapper.selectList(any())).thenReturn(List.of(
                University.builder().id(100L).name("甲大学").imageUrl("https://cdn.example/jia.png")
                        .provinceName("江苏").cityName("扬州").category("综合").nature("公办")
                        .educationLevel("本科").recommendationRate(new BigDecimal("15"))
                        .hasDoctorate(true).hasMaster(true).department("省属").build(),
                University.builder().id(200L).name("乙大学").provinceName("上海").cityName("上海")
                        .recommendationRate(new BigDecimal("20")).build()));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1, 2, 3, 4))).thenReturn(Map.of(
                1, exactWithLevel("0.80", "保"),
                2, exactWithLevel("0.80", "保"),
                3, exactWithLevel("0.50", "稳"),
                4, exactWithLevel("0.20", "搏")));
        when(constraintMatcher.matchConstraints(any(MemberGaokao.class))).thenReturn(List.of());
        when(safetyService.buildBatchContext(any(MemberGaokao.class), any())).thenReturn(null);
        when(majorSearchMapper.countGroupMatches(any(), anyList())).thenReturn(List.of(
                AdmissionMajorMatchCount.builder().groupId(3).matchedCount(2L).otherCount(1L).build(),
                AdmissionMajorMatchCount.builder().groupId(2).matchedCount(3L).otherCount(0L).build(),
                AdmissionMajorMatchCount.builder().groupId(1).matchedCount(1L).otherCount(2L).build()));

        IPage<AdmissionUniversityPageVO> result = service.pageUniversities(dto);

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords()).extracting(AdmissionUniversityPageVO::getUniversityId)
                .containsExactly(200L, 100L);
        AdmissionUniversityPageVO yi = result.getRecords().get(0);
        assertThat(yi.getSafetyLevel()).isEqualByComparingTo("0.50");
        assertThat(yi.getRepresentativeGroupId()).isEqualTo(3);
        assertThat(yi.getAdmissionCountTotal()).isNull();
        assertThat(yi.getEnrollmentCountTotal()).isEqualTo(10L);
        assertThat(yi.getGroups()).singleElement().satisfies(group -> {
            assertThat(group.getMatchedMajorCount()).isEqualTo(2);
            assertThat(group.getOtherMajorCount()).isEqualTo(1);
        });

        AdmissionUniversityPageVO jia = result.getRecords().get(1);
        assertThat(jia.getUniversityName()).isEqualTo("甲大学");
        assertThat(jia.getUniversityImageUrl()).isEqualTo("https://cdn.example/jia.png");
        assertThat(jia.getProvinceName()).isEqualTo("江苏");
        assertThat(jia.getCityName()).isEqualTo("示例城市");
        assertThat(jia.getSafetyLevel()).isEqualByComparingTo("0.80");
        assertThat(jia.getLevelShort()).isEqualTo("保");
        assertThat(jia.getRepresentativeGroupId()).isEqualTo(1);
        assertThat(jia.getAdmissionCountTotal()).isEqualTo(25L);
        assertThat(jia.getEnrollmentCountTotal()).isEqualTo(50L);
        assertThat(jia.getHistoryScores()).singleElement().satisfies(score -> {
            assertThat(score.getMinScore()).isEqualTo(600);
            assertThat(score.getAdmissionCount()).isEqualTo(6);
            assertThat(score.getEnrollmentCount()).isEqualTo(8);
        });
        assertThat(jia.getGroups()).extracting(group -> group.getGroup().getGroupCode())
                .containsExactly("301", "302");
        assertThat(jia.getGroups().get(0).getMatchedMajorCount()).isEqualTo(3);
        assertThat(jia.getGroups().get(0).getOtherMajorCount()).isZero();
        assertThat(jia.getGroups().get(1).getMatchedMajorCount()).isEqualTo(1);
        assertThat(jia.getGroups().get(1).getOtherMajorCount()).isEqualTo(2);
        verify(majorSearchMapper).countGroupMatches(any(), eq(List.of(3, 2, 1)));
    }

    @Test
    void pageUniversitiesKeepsUnrankableGroupsLastAndDoesNotFakeZero() {
        AdmissionGroup s1 = universitySummary(1, 100L, "甲大学", "002", 1, 2L);
        AdmissionGroup s2 = universitySummary(2, 100L, "甲大学", "001", 1, 2L);
        AdmissionGroup s3 = universitySummary(3, 100L, "甲大学", "009", 1, 2L);
        AdmissionGroup s4 = universitySummary(4, 200L, "乙大学", "002", 1, 2L);
        AdmissionGroup s5 = universitySummary(5, 200L, "乙大学", "001", 1, 2L);
        when(groupMapper.selectCandidatesByCondition(any())).thenReturn(List.of(
                candidate(1, 2026), candidate(2, 2026), candidate(3, 2026),
                candidate(4, 2026), candidate(5, 2026)));
        when(groupMapper.selectList(any())).thenReturn(
                List.of(s1, s2, s3, s4, s5),
                List.of(fullGroup(1, 100L, "甲大学", "002", null),
                        fullGroup(2, 100L, "甲大学", "001", null),
                        fullGroup(3, 100L, "甲大学", "009", null),
                        fullGroup(4, 200L, "乙大学", "002", null),
                        fullGroup(5, 200L, "乙大学", "001", null)));
        when(universityMapper.selectList(any())).thenReturn(List.of(
                University.builder().id(100L).name("甲大学").build(),
                University.builder().id(200L).name("乙大学").build()));
        when(groupSafetyCache.getAll(FINGERPRINT, List.of(1, 2, 3, 4, 5))).thenReturn(Map.of(
                1, exactWithLevel(null, "缺"),
                2, exactWithLevel("0", "禁"),
                3, exactWithLevel("0.80", "保"),
                4, exactWithLevel(null, "缺"),
                5, exactWithLevel("0", "禁")));
        when(constraintMatcher.matchConstraints(any(MemberGaokao.class))).thenReturn(List.of());
        when(safetyService.buildBatchContext(any(MemberGaokao.class), any())).thenReturn(null);
        when(majorSearchMapper.countGroupMatches(any(), anyList())).thenReturn(List.of());

        IPage<AdmissionUniversityPageVO> result = service.pageUniversities(dto);

        assertThat(result.getRecords()).extracting(AdmissionUniversityPageVO::getUniversityId)
                .containsExactly(100L, 200L);
        AdmissionUniversityPageVO jia = result.getRecords().get(0);
        assertThat(jia.getRepresentativeGroupId()).isEqualTo(3);
        assertThat(jia.getSafetyLevel()).isEqualByComparingTo("0.80");
        assertThat(jia.getGroups()).extracting(group -> group.getGroup().getGroupCode())
                .containsExactly("009", "001", "002");

        AdmissionUniversityPageVO yi = result.getRecords().get(1);
        assertThat(yi.getRepresentativeGroupId()).isEqualTo(5);
        assertThat(yi.getSafetyLevel()).isNull();
        assertThat(yi.getLevelShort()).isEqualTo("禁");
        assertThat(yi.getGroups()).extracting(group -> group.getGroup().getGroupCode())
                .containsExactly("001", "002");
    }

    @Test
    void universityGroupMajorsSplitsMatchedAndOtherInSafetyOrder() {
        AdmissionUniversityGroupMajorQueryDTO majorDto = new AdmissionUniversityGroupMajorQueryDTO();
        majorDto.setGroupId(7);
        majorDto.setBatch("本科批");
        majorDto.setPage(1);
        majorDto.setSize(10);
        AdmissionGroup group = group(7, 2026);
        when(groupMapper.selectById(7)).thenReturn(group);
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().id(11).groupId(7).majorCode("B").majorName("专业B").build(),
                AdmissionMajorScore.builder().id(12).groupId(7).majorCode("A").majorName("专业A").build(),
                AdmissionMajorScore.builder().id(13).groupId(7).majorCode("C").majorName("专业C").build()));
        when(constraintMatcher.matchConstraints(any(MemberGaokao.class))).thenReturn(List.of());
        when(safetyService.buildBatchContext(any(MemberGaokao.class), any())).thenReturn(null);
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            AdmissionMajorScore major = call.getArgument(1);
            return switch (major.getId()) {
                case 12 -> safety("0.90");
                case 11 -> safety("0.40");
                default -> safety(null);
            };
        });
        when(majorSearchMapper.selectGroupMatchFlags(any(), eq(List.of(7)))).thenReturn(List.of(
                AdmissionMajorMatchFlag.builder().id(12).matched(true).build(),
                AdmissionMajorMatchFlag.builder().id(11).matched(false).build(),
                AdmissionMajorMatchFlag.builder().id(13).matched(true).build()));

        AdmissionUniversityGroupMajorsVO result = service.universityGroupMajors(majorDto);

        assertThat(result.getGroupId()).isEqualTo(7);
        assertThat(result.getMatched()).extracting(AdmissionMajorPageVO::getId).containsExactly(12, 13);
        assertThat(result.getOther()).extracting(AdmissionMajorPageVO::getId).containsExactly(11);
    }

    private static AdmissionGroup universitySummary(int id, long universityId, String universityName,
                                                    String groupCode, Integer admissionCount, Long enrollmentCount) {
        return AdmissionGroup.builder()
                .id(id)
                .universityId(universityId)
                .universityName(universityName)
                .year((short) 2026)
                .batch("本科批")
                .groupCode(groupCode)
                .admissionCount(admissionCount)
                .enrollmentCount(enrollmentCount)
                .build();
    }

    private static AdmissionGroup fullGroup(int id, long universityId, String universityName,
                                            String groupCode, List<Map<String, Object>> history) {
        return AdmissionGroup.builder()
                .id(id)
                .universityId(universityId)
                .universityName(universityName)
                .cityName("示例城市")
                .year((short) 2026)
                .province("山西")
                .batch("本科批")
                .groupCode(groupCode)
                .groupName(groupCode + "组")
                .subjects(List.of("物理"))
                .requirementType("不限")
                .description("组描述")
                .history(history)
                .admissionCount(1)
                .enrollmentCount(1L)
                .build();
    }

    private static GroupSafetyCache.CachedSafety exactWithLevel(String level, String levelShort) {
        SafetyCalcResult safety = SafetyCalcResult.builder()
                .safetyLevel(level == null ? null : new BigDecimal(level))
                .levelShort(levelShort)
                .build();
        return GroupSafetyCache.CachedSafety.exact(safety);
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Map<Integer, GroupSafetyCache.CachedSafety>> cacheCaptor() {
        return ArgumentCaptor.forClass(Map.class);
    }

    private static AdmissionGroup group(int id, int year) {
        return AdmissionGroup.builder().id(id).year((short) year).province("山西")
                .subjects(List.of("理科")).requirementType("不限").build();
    }

    /** 安全系数筛选阶段的候选行：只带筛选需要的列 */
    private static AdmissionGroup candidate(int id, int year) {
        return AdmissionGroup.builder().id(id).year((short) year).batch("本科批").build();
    }
}
