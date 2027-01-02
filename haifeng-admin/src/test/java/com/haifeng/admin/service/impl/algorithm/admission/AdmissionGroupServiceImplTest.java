package com.haifeng.admin.service.impl.algorithm.admission;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.admin.excel.algorithm.admission.AdmissionImportDTO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.mapper.algorithm.PlanTypeDictMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.mapper.major.MajorMapper;
import com.haifeng.common.entity.major.Major;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService.Snapshot;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionGroupServiceImplTest {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Mock
    private AdmissionGroupMapper admissionGroupMapper;

    @Mock
    private AdmissionMajorScoreMapper admissionMajorScoreMapper;

    @Mock
    private UniversityMapper universityMapper;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private ConstraintDictMapper constraintDictMapper;

    @Mock
    private PlanTypeDictMapper planTypeDictMapper;

    @Mock
    private TransactionStatus transactionStatus;

    @Mock
    private AdmissionGroupConfigService admissionGroupConfigService;

    @Captor
    private ArgumentCaptor<LambdaQueryWrapper<AdmissionGroup>> groupLookupCaptor;

    @Mock
    private ProvinceReformService provinceReformService;

    @Mock
    private MajorMapper majorMapper;

    @InjectMocks
    private AdmissionGroupServiceImpl admissionGroupService;

    /** 纯单元测试没有 MyBatis 上下文，LambdaQueryWrapper 依赖的 TableInfo 缓存需手工初始化 */
    @BeforeAll
    static void initTableInfoCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AdmissionGroup.class);
        TableInfoHelper.initTableInfo(assistant, AdmissionMajorScore.class);
        TableInfoHelper.initTableInfo(assistant, Major.class);
    }

    @BeforeEach
    void setUp() {
        when(admissionGroupConfigService.get()).thenReturn(new Snapshot((short) 2026, "第四轮"));
        lenient().when(planTypeDictMapper.selectActivePlanTypes()).thenReturn(List.of("普通"));
        lenient().when(provinceReformService.getReformModel(any(), any())).thenReturn("3+1+2");
        lenient().when(provinceReformService.getSubjectPool(any()))
                .thenReturn(com.haifeng.common.service.algorithm.ProvinceReformService.DEFAULT_SUBJECT_POOL);
    }

    @Test
    void importWritesSubjectRequirementsToMajorDetail() {
        AdmissionImportDTO row = threePlusThreeRow("浙江", "物理,技术");
        when(provinceReformService.getReformModel(eq("浙江"), any())).thenReturn("3+3");
        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("杭州").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionGroupMapper.insert(any(AdmissionGroup.class))).thenAnswer(invocation -> {
            invocation.<AdmissionGroup>getArgument(0).setId(100);
            return 1;
        });
        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);
        when(admissionMajorScoreMapper.insert(majorCaptor.capture())).thenReturn(1);

        admissionGroupService.importData(buildExcel(row));

        assertThat(majorCaptor.getValue().getSubjects()).containsExactly("物理", "技术");
        assertThat(majorCaptor.getValue().getRequirementType()).isEqualTo("2选1");
    }

    @Test
    void importAcceptsTechnologyOutsideZhejiang() {
        AdmissionImportDTO row = threePlusThreeRow("山东", "物理,技术");
        when(provinceReformService.getReformModel(eq("山东"), any())).thenReturn("3+3");
        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("济南").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionGroupMapper.insert(any(AdmissionGroup.class))).thenAnswer(invocation -> {
            invocation.<AdmissionGroup>getArgument(0).setId(100);
            return 1;
        });
        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);
        when(admissionMajorScoreMapper.insert(majorCaptor.capture())).thenReturn(1);

        admissionGroupService.importData(buildExcel(row));

        assertThat(majorCaptor.getValue().getSubjects()).containsExactly("物理", "技术");
    }

    private AdmissionImportDTO threePlusThreeRow(String province, String subjects) {
        AdmissionImportDTO row = validRow();
        row.setProvince(province);
        row.setSubjectType("不分文理");
        row.setSubjectsStr(subjects);
        row.setRequirementType("2选1");
        return row;
    }

    @Test
    void importRejectsMissingPlanTypeColumn() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<List<String>> headers = List.of(List.of("大学名"));
        EasyExcel.write(out).head(headers).sheet("导入").doWrite(List.of(List.of("测试大学")));
        MockMultipartFile file = new MockMultipartFile("file", "group.xlsx", XLSX_CONTENT_TYPE, out.toByteArray());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("缺少招生类型列");
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void importRejectsPlanTypeNotInActiveDict() {
        AdmissionImportDTO row = validRow();
        row.setPlanType("不存在类型");
        MockMultipartFile file = buildExcel(row);
        stubUniversity();
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("招生类型[不存在类型]不存在或未启用");
        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
    }

    @Test
    void importRejectsDifferentPlanTypesWithinSameGroup() {
        AdmissionImportDTO first = validRow();
        first.setPlanType("普通");
        AdmissionImportDTO second = validRow();
        second.setMajorCode("080902");
        second.setPlanType("国家专项");
        MockMultipartFile file = buildExcel(List.of(first, second));
        stubUniversity();
        when(planTypeDictMapper.selectActivePlanTypes()).thenReturn(List.of("普通", "国家专项"));
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同一专业组招生类型不一致");
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void importPersistsPlanTypeOnNewGroup() {
        AdmissionImportDTO row = validRow();
        row.setPlanType("国家专项");
        MockMultipartFile file = buildExcel(row);
        stubUniversity();
        when(planTypeDictMapper.selectActivePlanTypes()).thenReturn(List.of("国家专项"));
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ArgumentCaptor<AdmissionGroup> groupCaptor = ArgumentCaptor.forClass(AdmissionGroup.class);
        when(admissionGroupMapper.insert(groupCaptor.capture())).thenAnswer(invocation -> {
            invocation.<AdmissionGroup>getArgument(0).setId(100);
            return 1;
        });
        when(admissionMajorScoreMapper.insert(any(AdmissionMajorScore.class))).thenReturn(1);

        admissionGroupService.importData(file);

        assertThat(groupCaptor.getValue().getPlanType()).isEqualTo("国家专项");
    }

    @Test
    void importRejectsMissingSubjectType() {
        AdmissionImportDTO row = validRow();
        row.setSubjectType(null);
        MockMultipartFile file = buildExcel(row);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第2行: 科类不能为空");
        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
    }

    @Test
    void importRejectsSubjectTypeNotMatchingProvinceReformModel() {
        AdmissionImportDTO row = validRow();
        row.setSubjectType("理科");
        MockMultipartFile file = buildExcel(row);
        lenient().when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("广州").build());
        lenient().when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("科类[理科]与广东2025年改革模式[3+1+2]不符");
        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
    }

    @Test
    void importKeepsPhysicsAndHistoryGroupsWithSameCodeSeparate() {
        AdmissionImportDTO physics = validRow();
        AdmissionImportDTO history = validRow();
        history.setSubjectType("历史类");
        MockMultipartFile file = buildExcel(List.of(physics, history));

        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("广州").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        int[] nextId = {100};
        ArgumentCaptor<AdmissionGroup> groupCaptor = ArgumentCaptor.forClass(AdmissionGroup.class);
        when(admissionGroupMapper.insert(groupCaptor.capture())).thenAnswer(invocation -> {
            AdmissionGroup group = invocation.getArgument(0);
            group.setId(nextId[0]++);
            return 1;
        });

        admissionGroupService.importData(file);

        assertThat(groupCaptor.getAllValues()).extracting(AdmissionGroup::getSubjectType)
                .containsExactly("物理类", "历史类");
        verify(admissionMajorScoreMapper, times(2)).insert(any(AdmissionMajorScore.class));
        verify(admissionGroupConfigService).get();
    }

    @ParameterizedTest
    @CsvSource({"文科, 历史类", "理科, 物理类"})
    void importNormalizesTraditionalCategoryToUnifiedYearCategory(String rawCategory, String expectedGroupCategory) {
        AdmissionImportDTO row = validRow();
        row.setProvince("河南");
        row.setScoreYear((short) 2024);
        row.setSubjectType(rawCategory);
        row.setSubjectsStr(rawCategory);
        row.setRequirementType("必选1");
        MockMultipartFile file = buildExcel(row);
        when(provinceReformService.getReformModel("河南", (short) 2024)).thenReturn("传统文理");
        when(provinceReformService.getReformModel("河南", (short) 2026)).thenReturn("3+1+2");
        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("郑州").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ArgumentCaptor<AdmissionGroup> groupCaptor = ArgumentCaptor.forClass(AdmissionGroup.class);
        when(admissionGroupMapper.insert(groupCaptor.capture())).thenAnswer(invocation -> {
            invocation.<AdmissionGroup>getArgument(0).setId(100);
            return 1;
        });
        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);
        when(admissionMajorScoreMapper.insert(majorCaptor.capture())).thenReturn(1);

        admissionGroupService.importData(file);

        assertThat(groupCaptor.getValue().getYear()).isEqualTo((short) 2026);
        assertThat(groupCaptor.getValue().getSubjectType()).isEqualTo(expectedGroupCategory);
        assertThat(majorCaptor.getValue().getSubjects()).isEmpty();
        assertThat(majorCaptor.getValue().getRequirementType()).isEqualTo("不限");
        List<?> history = (List<?>) majorCaptor.getValue().getHistory();
        assertThat(((Map<?, ?>) history.get(0)).get("subjectType")).isEqualTo(rawCategory);
    }

    @Test
    void importNormalizesTraditionalCategoryToUnifiedForThreePlusThree() {
        AdmissionImportDTO row = validRow();
        row.setProvince("山东");
        row.setScoreYear((short) 2019);
        row.setSubjectType("文科");
        MockMultipartFile file = buildExcel(row);
        when(provinceReformService.getReformModel("山东", (short) 2019)).thenReturn("传统文理");
        when(provinceReformService.getReformModel("山东", (short) 2026)).thenReturn("3+3");
        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("济南").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ArgumentCaptor<AdmissionGroup> groupCaptor = ArgumentCaptor.forClass(AdmissionGroup.class);
        when(admissionGroupMapper.insert(groupCaptor.capture())).thenAnswer(invocation -> {
            invocation.<AdmissionGroup>getArgument(0).setId(100);
            return 1;
        });
        when(admissionMajorScoreMapper.insert(any(AdmissionMajorScore.class))).thenReturn(1);

        admissionGroupService.importData(file);

        assertThat(groupCaptor.getValue().getSubjectType()).isEqualTo("不分文理");
    }

    @Test
    void importStillValidatesCategoryAgainstScoreYear() {
        AdmissionImportDTO row = validRow();
        row.setProvince("河南");
        row.setScoreYear((short) 2024);
        row.setSubjectType("物理类");
        MockMultipartFile file = buildExcel(row);
        when(provinceReformService.getReformModel("河南", (short) 2024)).thenReturn("传统文理");
        lenient().when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of());

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("科类[物理类]与河南2024年改革模式[传统文理]不符");
        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
    }

    @Test
    void importClearsLegacyCategoryMarkerOnExistingMajor() {
        AdmissionImportDTO row = validRow();
        row.setProvince("河南");
        row.setScoreYear((short) 2024);
        row.setSubjectType("文科");
        MockMultipartFile file = buildExcel(row);
        when(provinceReformService.getReformModel("河南", (short) 2024)).thenReturn("传统文理");
        when(provinceReformService.getReformModel("河南", (short) 2026)).thenReturn("3+1+2");
        stubExistingGroup(storedMajor(101, "080901", List.of(Map.of("year", 2023))));
        AdmissionMajorScore existingMajor = AdmissionMajorScore.builder()
                .id(101)
                .majorCode("080901")
                .subjects(List.of("文科"))
                .requirementType("必选1")
                .build();
        when(admissionMajorScoreMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(existingMajor);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);

        admissionGroupService.importData(file);

        assertThat(existingMajor.getSubjects()).isEmpty();
        assertThat(existingMajor.getRequirementType()).isEqualTo("不限");
        verify(admissionMajorScoreMapper).updateById(existingMajor);
        verify(admissionMajorScoreMapper).appendHistory(eq(101), eq(2024), any());
    }

    @Test
    void preValidateAndImportEachReadOneSnapshotWithoutChangingScoreYear() {
        MockMultipartFile file = buildExcel(validRow());
        stubUniversity();
        when(admissionGroupConfigService.get()).thenReturn(
                new Snapshot((short) 2027, "第四轮"), new Snapshot((short) 2028, "第五轮"));
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionGroupMapper.insert(any(AdmissionGroup.class))).thenAnswer(invocation -> {
            AdmissionGroup group = invocation.getArgument(0);
            group.setId(100);
            return 1;
        });

        assertThat(admissionGroupService.preValidate(file)).isNull();
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
        admissionGroupService.importData(file);

        verify(admissionGroupConfigService, times(2)).get();
        verify(admissionGroupMapper, times(2)).selectOne(groupLookupCaptor.capture());
        List<LambdaQueryWrapper<AdmissionGroup>> lookups = groupLookupCaptor.getAllValues();
        assertGroupLookupYear(lookups.get(0), (short) 2027);
        assertGroupLookupYear(lookups.get(1), (short) 2028);

        ArgumentCaptor<AdmissionGroup> groupCaptor = ArgumentCaptor.forClass(AdmissionGroup.class);
        verify(admissionGroupMapper).insert(groupCaptor.capture());
        assertThat(groupCaptor.getValue().getYear()).isEqualTo((short) 2028);

        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);
        verify(admissionMajorScoreMapper).insert(majorCaptor.capture());
        List<?> history = (List<?>) majorCaptor.getValue().getHistory();
        assertThat(history).hasSize(1);
        assertThat(((Map<?, ?>) history.get(0)).get("year")).isEqualTo(2025);
        verify(provinceReformService, times(2)).getReformModel("广东", (short) 2025);
        verify(provinceReformService).getReformModel("广东", (short) 2027);
        verify(provinceReformService).getReformModel("广东", (short) 2028);
    }

    private static void assertGroupLookupYear(LambdaQueryWrapper<AdmissionGroup> lookup, short year) {
        assertThat(lookup.getSqlSegment()).contains("year =");
        assertThat(lookup.getParamNameValuePairs().values()).contains(year);
    }

    @Test
    void importRejectsConstraintNameNotInActiveDictBeforeInserting() {
        AdmissionImportDTO row = validRow();
        row.setConstraintsStr("不存在的限制");
        MockMultipartFile file = buildExcel(row);

        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("广州").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of("色盲不可报考"));

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第2行")
                .hasMessageContaining("不存在的限制")
                .extracting("code")
                .isEqualTo(400);

        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
        verify(admissionMajorScoreMapper, never()).insert(any(AdmissionMajorScore.class));
    }

    @Test
    void importAcceptsConstraintNameInActiveDict() {
        AdmissionImportDTO row = validRow();
        row.setConstraintsStr("色盲不可报考");
        MockMultipartFile file = buildExcel(row);

        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("广州").build());
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        when(constraintDictMapper.selectActiveNames()).thenReturn(List.of("色盲不可报考"));
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionGroupMapper.insert(any(AdmissionGroup.class))).thenAnswer(invocation -> {
            AdmissionGroup group = invocation.getArgument(0);
            group.setId(100);
            return 1;
        });
        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);

        admissionGroupService.importData(file);

        verify(admissionMajorScoreMapper).insert(majorCaptor.capture());
        assertThat(majorCaptor.getValue().getConstraints()).containsExactly("色盲不可报考");
    }

    @Test
    void importStoresBlankZeroNumericAndDigitTextTuition() throws Exception {
        MockMultipartFile file = buildTuitionWorkbook(false, null, "   ", 0, 5500.0, "005500", "2147483647");
        stubUniversity();
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionGroupMapper.insert(any(AdmissionGroup.class))).thenAnswer(invocation -> {
            AdmissionGroup group = invocation.getArgument(0);
            group.setId(100);
            return 1;
        });
        ArgumentCaptor<AdmissionMajorScore> majorCaptor = ArgumentCaptor.forClass(AdmissionMajorScore.class);

        admissionGroupService.importData(file);

        verify(admissionMajorScoreMapper, times(6)).insert(majorCaptor.capture());
        assertThat(majorCaptor.getAllValues()).extracting(AdmissionMajorScore::getTuition)
                .containsExactly(null, null, 0, 5500, 5500, Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @MethodSource("invalidTuitionCells")
    void importRejectsWholeBatchWhenAnyTuitionIsInvalid(Object invalidTuition) throws Exception {
        MockMultipartFile file = buildTuitionWorkbook(false, 0, invalidTuition);

        assertThat(admissionGroupService.preValidate(file)).contains("第3行", "学费");
        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第3行")
                .hasMessageContaining("学费")
                .extracting("code")
                .isEqualTo(400);

        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
        verify(admissionGroupMapper, never()).insert(any(AdmissionGroup.class));
        verify(admissionMajorScoreMapper, never()).insert(any(AdmissionMajorScore.class));
    }

    private static List<Object> invalidTuitionCells() {
        return List.of(-1, 5000.5, 1.0000000000000002, 2147483648L, "2147483648", "5000元/年",
                "5,000", "5000.0", "1e3", "-1", true);
    }

    @ParameterizedTest
    @CsvSource({", 0, 0, 1", ", 5500, 5500, 1", "0, 5500, 0, 0", "5500, , 5500, 0"})
    void importOnlyFillsNullTuition(Integer stored, Integer incoming, int result, int updateCount) throws Exception {
        MockMultipartFile file = buildTuitionWorkbook(true, (Object) incoming);
        stubUniversity();
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class)))
                .thenReturn(AdmissionGroup.builder().id(100).build());
        AdmissionMajorScore existingMajor = AdmissionMajorScore.builder().id(101).tuition(stored).build();
        when(admissionMajorScoreMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(existingMajor);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);

        admissionGroupService.importData(file);

        assertThat(existingMajor.getTuition()).isEqualTo(result);
        verify(admissionMajorScoreMapper, times(updateCount)).updateById(existingMajor);
        verify(admissionMajorScoreMapper).appendHistory(eq(101), eq(2025), any());
    }

    @Test
    void importRejectsDuplicateMajorAndYearDespiteDifferentTuitionCellTypes() throws Exception {
        MockMultipartFile file = buildTuitionWorkbook(true, 0, "0");
        stubUniversity();

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第3行")
                .hasMessageContaining("同一专业组内重复");

        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @ParameterizedTest
    @CsvSource({"false, 12", "true, 0"})
    void reimportOnlyFillsMissingEnrollmentCount(boolean explicitNull, int incoming) {
        AdmissionImportDTO row = validRow();
        row.setEnrollmentCount(incoming);
        row.setAdmissionCount(50);
        row.setMinScore(680);
        row.setGroupName("不写入的新组名");
        row.setDuration("不写入的学制");
        MockMultipartFile file = buildEnrollmentWorkbook(row);
        Map<String, Object> year = new HashMap<>(Map.of("year", 2025, "admissionCount", 10, "minScore", 620));
        if (explicitNull) {
            year.put("enrollmentCount", null);
        }
        AdmissionGroup group = stubExistingGroup(storedMajor(101, "080901", List.of(
                Map.of("year", 2025.5, "enrollmentCount", 3),
                Map.of("year", 4_294_969_321L, "enrollmentCount", 4),
                year, Map.of("year", 2024, "enrollmentCount", 7))));
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionMajorScoreMapper.fillMissingEnrollmentCount(101, 100, "080901", 2025, incoming))
                .thenReturn(1);

        assertThat(admissionGroupService.preValidate(file)).isNull();
        assertThat(admissionGroupService.importData(file).getUpdated()).isEqualTo(1);

        verify(admissionMajorScoreMapper).fillMissingEnrollmentCount(101, 100, "080901", 2025, incoming);
        verify(admissionGroupMapper, never()).updateById(any(AdmissionGroup.class));
        verify(admissionMajorScoreMapper, never()).selectOne(any(LambdaQueryWrapper.class));
        verify(admissionMajorScoreMapper, never()).updateById(any(AdmissionMajorScore.class));
        verify(admissionMajorScoreMapper, never()).appendHistory(any(), any(), any());
        verify(admissionMajorScoreMapper, never()).insert(any(AdmissionMajorScore.class));
        verify(transactionManager).commit(transactionStatus);
        assertThat(group.getGroupName()).isEqualTo("已有组名");
    }

    @ParameterizedTest
    @CsvSource({",", "0, 12", "5, 12"})
    void reimportRejectsSameYearWithoutNewPlanOrWhenFirstMatchAlreadyHasOne(Integer stored, Integer incoming) {
        AdmissionImportDTO row = validRow();
        row.setEnrollmentCount(incoming);
        MockMultipartFile file = buildEnrollmentWorkbook(row);
        Map<String, Object> firstYear = new HashMap<>();
        firstYear.put("year", "2025");
        firstYear.put("enrollmentCount", stored);
        stubExistingGroup(storedMajor(101, "080901", List.of(firstYear, Map.of("year", 2025))));

        assertThat(admissionGroupService.preValidate(file)).contains("第2行", "2025年数据已存在");
        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("2025年数据已存在");
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void reimportRejectsTwoPlanRowsForTheSameMajorAndYearWithinFile() {
        AdmissionImportDTO first = validRow();
        first.setEnrollmentCount(12);
        AdmissionImportDTO second = validRow();
        second.setEnrollmentCount(15);
        MockMultipartFile file = buildEnrollmentWorkbook(first, second);
        stubExistingGroup(storedMajor(101, "080901", List.of(Map.of("year", 2025))));

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第3行")
                .hasMessageContaining("同一专业组内重复");
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void reimportStillValidatesEnrollmentCountRangeBeforeWriting() {
        AdmissionImportDTO row = validRow();
        row.setEnrollmentCount(-1);
        MockMultipartFile file = buildEnrollmentWorkbook(row);
        stubExistingGroup(storedMajor(101, "080901", List.of(Map.of("year", 2025))));

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第2行: 招生人数范围0-99999");
        verify(transactionManager, never()).getTransaction(any(TransactionDefinition.class));
    }

    @Test
    void reimportDoesNotUseBackfillRowForGroupFieldsInMixedImport() {
        AdmissionImportDTO backfill = validRow();
        backfill.setEnrollmentCount(12);
        backfill.setGroupName("不应写入的组名");
        AdmissionImportDTO append = validRow();
        append.setScoreYear((short) 2024);
        append.setEnrollmentCount(9);
        append.setGroupName("常规导入组名");
        MockMultipartFile file = buildEnrollmentWorkbook(backfill, append);
        AdmissionGroup group = stubExistingGroup(storedMajor(101, "080901", List.of(Map.of("year", 2025))));
        when(admissionMajorScoreMapper.selectOne(any(LambdaQueryWrapper.class)))
                .thenReturn(AdmissionMajorScore.builder().id(101).build());
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionMajorScoreMapper.fillMissingEnrollmentCount(101, 100, "080901", 2025, 12)).thenReturn(1);

        admissionGroupService.importData(file);

        verify(admissionGroupMapper).updateById(group);
        assertThat(group.getGroupName()).isEqualTo("常规导入组名");
        ArgumentCaptor<Object> appended = ArgumentCaptor.forClass(Object.class);
        verify(admissionMajorScoreMapper).appendHistory(eq(101), eq(2024), appended.capture());
        assertThat(((Map<?, ?>) appended.getValue()).get("enrollmentCount")).isEqualTo(9);
    }

    @Test
    void reimportRollsBackWholeBatchWhenBackfillLosesRaceAfterValidation() {
        AdmissionImportDTO first = validRow();
        first.setEnrollmentCount(12);
        AdmissionImportDTO second = validRow();
        second.setMajorCode("080902");
        second.setEnrollmentCount(15);
        MockMultipartFile file = buildEnrollmentWorkbook(first, second);
        stubExistingGroup(storedMajor(101, "080901", List.of(Map.of("year", 2025))),
                storedMajor(102, "080902", List.of(Map.of("year", 2025))));
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(admissionMajorScoreMapper.fillMissingEnrollmentCount(101, 100, "080901", 2025, 12)).thenReturn(1);
        when(admissionMajorScoreMapper.fillMissingEnrollmentCount(102, 100, "080902", 2025, 15)).thenReturn(0);

        assertThatThrownBy(() -> admissionGroupService.importData(file))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("第3行")
                .hasMessageContaining("计划人数已存在");
        verify(admissionMajorScoreMapper).fillMissingEnrollmentCount(101, 100, "080901", 2025, 12);
        verify(transactionStatus).setRollbackOnly();
        verify(transactionManager).rollback(transactionStatus);
        verify(transactionManager, never()).commit(transactionStatus);
    }

    private MockMultipartFile buildEnrollmentWorkbook(AdmissionImportDTO... rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<List<String>> headers = List.of("大学名", "年份", "省份", "批次", "科类", "专业组代码", "专业代码", "专业名称",
                "专业组名称", "招生类型", "学制", "录取人数", "招生人数", "最低分").stream().map(List::of).toList();
        // 直接写工作簿单元格，不调用只支持读取的 ExcelIntegerConverter。
        List<List<Object>> cells = Arrays.stream(rows).map(row -> Arrays.<Object>asList(
                row.getUniversityName(), row.getScoreYear(), row.getProvince(), row.getBatch(), row.getSubjectType(),
                row.getGroupCode(), row.getMajorCode(), row.getMajorName(), row.getGroupName(), row.getPlanType(),
                row.getDuration(), row.getAdmissionCount(), row.getEnrollmentCount(), row.getMinScore())).toList();
        EasyExcel.write(out).head(headers).sheet("导入").doWrite(cells);
        return new MockMultipartFile("file", "group.xlsx", XLSX_CONTENT_TYPE, out.toByteArray());
    }

    private AdmissionGroup stubExistingGroup(AdmissionMajorScore... majors) {
        stubUniversity();
        AdmissionGroup group = AdmissionGroup.builder().id(100).groupName("已有组名").build();
        when(admissionGroupMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(group);
        when(admissionMajorScoreMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(majors));
        return group;
    }

    private AdmissionMajorScore storedMajor(int id, String majorCode, List<? extends Map<String, ?>> history) {
        return AdmissionMajorScore.builder().id(id).majorCode(majorCode).history(history).build();
    }

    private void stubUniversity() {
        when(universityMapper.selectIdAndCityByName("测试大学"))
                .thenReturn(University.builder().id(1L).name("测试大学").cityName("广州").build());
    }

    private MockMultipartFile buildTuitionWorkbook(boolean sameMajor, Object... tuitionValues) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("导入");
            Row header = sheet.createRow(0);
            List<String> columns = List.of("大学名", "年份", "省份", "批次", "科类", "专业组代码", "专业代码", "专业名称", "学费", "招生类型");
            for (int i = 0; i < columns.size(); i++) {
                header.createCell(i).setCellValue(columns.get(i));
            }
            for (int i = 0; i < tuitionValues.length; i++) {
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue("测试大学");
                row.createCell(1).setCellValue(2025);
                row.createCell(2).setCellValue("广东");
                row.createCell(3).setCellValue("本科批");
                row.createCell(4).setCellValue("物理类");
                row.createCell(5).setCellValue("G01");
                row.createCell(6).setCellValue("08090" + (sameMajor ? 1 : i + 1));
                row.createCell(7).setCellValue("计算机科学与技术");
                row.createCell(9).setCellValue("普通");
                Cell tuitionCell = row.createCell(8);
                Object tuition = tuitionValues[i];
                if (tuition instanceof Number amount) {
                    tuitionCell.setCellValue(amount.doubleValue());
                } else if (tuition instanceof String text) {
                    tuitionCell.setCellValue(text);
                } else if (tuition instanceof Boolean flag) {
                    tuitionCell.setCellValue(flag);
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "group.xlsx", XLSX_CONTENT_TYPE, out.toByteArray());
        }
    }

    private AdmissionImportDTO validRow() {
        AdmissionImportDTO row = new AdmissionImportDTO();
        row.setUniversityName("测试大学");
        row.setScoreYear((short) 2025);
        row.setProvince("广东");
        row.setBatch("本科批");
        row.setSubjectType("物理类");
        row.setGroupCode("G01");
        row.setPlanType("普通");
        row.setMajorCode("080901");
        row.setMajorName("计算机科学与技术");
        return row;
    }

    private MockMultipartFile buildExcel(AdmissionImportDTO row) {
        return buildExcel(List.of(row));
    }

    private MockMultipartFile buildExcel(List<AdmissionImportDTO> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, AdmissionImportDTO.class).sheet("导入").doWrite(rows);
        return new MockMultipartFile("file", "group.xlsx", XLSX_CONTENT_TYPE, out.toByteArray());
    }
}
