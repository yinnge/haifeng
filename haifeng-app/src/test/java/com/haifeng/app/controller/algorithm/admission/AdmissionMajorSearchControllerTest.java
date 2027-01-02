package com.haifeng.app.controller.algorithm.admission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorSearchPageVO;
import com.haifeng.app.vo.algorithm.admission.YearScoreVO;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdmissionMajorSearchControllerTest {
    private static final String SEARCH_PATH = "/api/v1/app/admission/major/search/page";
    private static final String GROUP_PATH = "/api/v1/app/admission/group/page";
    private static final String BATCH = "本科批";
    private static final String CATALOG_MAJOR_IDS = "catalogMajorIds";
    private static final long SNOWFLAKE_ID = 1_963_748_291_054_372_865L;

    private final AdmissionQueryService service = mock(AdmissionQueryService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AdmissionQueryController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void allowsOmittingCatalogMajorIds(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        assertThat(captureQuery(path).getCatalogMajorIds()).isNullOrEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void bindsIndexedCatalogMajorIdsAsLongs(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH)
                        .param("catalogMajorIds[0]", Long.toString(SNOWFLAKE_ID))
                        .param("catalogMajorIds[1]", "42"))
                .andExpect(status().isOk());

        assertThat(captureQuery(path).getCatalogMajorIds()).containsExactly(SNOWFLAKE_ID, 42L);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void bindsRepeatedCatalogMajorIdsAsLongs(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH)
                        .param(CATALOG_MAJOR_IDS, "42", Long.toString(SNOWFLAKE_ID)))
                .andExpect(status().isOk());

        assertThat(captureQuery(path).getCatalogMajorIds()).containsExactly(42L, SNOWFLAKE_ID);
    }

    @ParameterizedTest
    @CsvSource(value = {
            SEARCH_PATH + ", null, null", GROUP_PATH + ", null, null",
            SEARCH_PATH + ", 0, null", GROUP_PATH + ", 0, null",
            SEARCH_PATH + ", null, 8000", GROUP_PATH + ", null, 8000",
            SEARCH_PATH + ", 6000, 6000", GROUP_PATH + ", 6000, 6000"
    }, nullValues = "null")
    void bindsOptionalIntegerTuitionBounds(String path, Integer minTuition, Integer maxTuition) throws Exception {
        var request = get(path).param("batch", BATCH);
        if (minTuition != null) {
            request.param("minTuition", minTuition.toString());
        }
        if (maxTuition != null) {
            request.param("maxTuition", maxTuition.toString());
        }
        mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        AdmissionGroupQueryDTO dto = captureQuery(path);
        assertThat(dto.getMinTuition()).isEqualTo(minTuition);
        assertThat(dto.getMaxTuition()).isEqualTo(maxTuition);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void rejectsNegativeOrNonIntegerTuitionBeforeCallingService(String path) throws Exception {
        for (String parameter : List.of("minTuition", "maxTuition")) {
            for (String invalid : List.of("-1", "1.5", "2147483648")) {
                mvc.perform(get(path).param("batch", BATCH).param(parameter, invalid))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value(400));
            }
        }
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void rejectsReversedTuitionRangeBeforeCallingService(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH).param("minTuition", "6001").param("maxTuition", "6000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void searchBindsExistingFiltersAndSortAlongsideCatalogMajorIds() throws Exception {
        mvc.perform(get(SEARCH_PATH).param("batch", BATCH)
                        .param(CATALOG_MAJOR_IDS, Long.toString(SNOWFLAKE_ID))
                        .param("page", "2")
                        .param("size", "20")
                        .param("gaokaoProvince", "广西")
                        .param("gaokaoYear", "2026")
                        .param("subjectFilter", "true")
                        .param("minSafetyLevel", "0.2")
                        .param("maxSafetyLevel", "0.8")
                        .param("locations[0].provinceName", "浙江")
                        .param("locations[0].cities", "杭州", "宁波")
                        .param("tags", "985", "211")
                        .param("sort", "SAFETY_ASC"))
                .andExpect(status().isOk());

        AdmissionGroupQueryDTO dto = captureQuery(SEARCH_PATH);
        assertThat(dto.getCatalogMajorIds()).containsExactly(SNOWFLAKE_ID);
        assertThat(dto.getBatch()).isEqualTo(BATCH);
        assertThat(dto.getPage()).isEqualTo(2);
        assertThat(dto.getSize()).isEqualTo(20);
        assertThat(dto.getGaokaoProvince()).isEqualTo("广西");
        assertThat(dto.getGaokaoYear()).isEqualTo((short) 2026);
        assertThat(dto.getMinSafetyLevel()).isEqualByComparingTo("0.2");
        assertThat(dto.getMaxSafetyLevel()).isEqualByComparingTo("0.8");
        assertThat(dto.getLocations()).hasSize(1);
        assertThat(dto.getLocations().get(0).getProvinceName()).isEqualTo("浙江");
        assertThat(dto.getLocations().get(0).getCities()).containsExactly("杭州", "宁波");
        assertThat(dto.getTags()).containsExactly("985", "211");
        assertThat(dto.getSort()).isSameAs(AdmissionGroupSort.SAFETY_ASC);
    }

    @ParameterizedTest
    @CsvSource({
            "catalogMajorIds, 0",
            "catalogMajorIds[0], -1",
            "catalogMajorIds[0], ''",
            "catalogMajorIds, ' '",
            "catalogMajorIds, not-a-number",
            "catalogMajorIds[0], 9223372036854775808",
            "catalogMajorIds[1], 42"
    })
    void searchRejectsInvalidCatalogMajorIds(String parameter, String value) throws Exception {
        mvc.perform(get(SEARCH_PATH).param("batch", BATCH).param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void rejectsExplicitlyEmptyCatalogMajorIds(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH).param(CATALOG_MAJOR_IDS, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void searchRejectsBlankEntryAmongRepeatedCatalogMajorIds() throws Exception {
        mvc.perform(get(SEARCH_PATH).param("batch", BATCH).param(CATALOG_MAJOR_IDS, "42", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void allowsExactlyOneHundredCatalogMajorIds(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH).param(CATALOG_MAJOR_IDS, catalogIds(100)))
                .andExpect(status().isOk());

        assertThat(captureQuery(path).getCatalogMajorIds()).hasSize(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {SEARCH_PATH, GROUP_PATH})
    void rejectsMoreThanOneHundredCatalogMajorIds(String path) throws Exception {
        mvc.perform(get(path).param("batch", BATCH).param(CATALOG_MAJOR_IDS, catalogIds(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void searchReturnsMajorAndGroupFieldsInTheSameRecord() throws Exception {
        AdmissionMajorPageVO major = AdmissionMajorPageVO.builder()
                .id(11)
                .majorCode("080901")
                .majorName("计算机科学与技术")
                .tuition(5500)
                .description("专业描述")
                .safetyLevel(new BigDecimal("0.65"))
                .historyScores(List.of(YearScoreVO.builder().year((short) 2025).minScore(580).build()))
                .build();
        long universityId = 1_963_748_291_054_372_866L;
        Page<AdmissionMajorSearchPageVO> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(AdmissionMajorSearchPageVO.builder()
                .major(major)
                .groupId(21)
                .universityId(universityId)
                .universityName("示例大学")
                .universityImageUrl("https://cdn.example/logo.png")
                .universityProvinceName("辽宁")
                .universityCategory("医药")
                .universityNature("公办")
                .universityTags(List.of("保研资格"))
                .cityName("沈阳")
                .groupCode("001")
                .groupName("物理组")
                .groupSubjectType("物理类")
                .groupSubjects(List.of("物理", "化学"))
                .groupRequirementType("必选2")
                .groupDescription("医学类组")
                .planType("国家专项")
                .enrollmentCode("1234")
                .batch(BATCH)
                .sourceYear((short) 2025)
                .historicalReference(true)
                .admissionCount(35)
                .enrollmentCount(50)
                .build()));
        when(service.searchMajors(any(AdmissionGroupQueryDTO.class))).thenReturn(page);

        mvc.perform(get(SEARCH_PATH).param("batch", BATCH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(11))
                .andExpect(jsonPath("$.data.records[0].majorCode").value("080901"))
                .andExpect(jsonPath("$.data.records[0].majorName").value("计算机科学与技术"))
                .andExpect(jsonPath("$.data.records[0].tuition").isNumber())
                .andExpect(jsonPath("$.data.records[0].tuition").value(5500))
                .andExpect(jsonPath("$.data.records[0].safetyLevel").value(0.65))
                .andExpect(jsonPath("$.data.records[0].historyScores[0].minScore").value(580))
                .andExpect(jsonPath("$.data.records[0].groupId").value(21))
                .andExpect(jsonPath("$.data.records[0].groupCode").value("001"))
                .andExpect(jsonPath("$.data.records[0].universityId").isString())
                .andExpect(jsonPath("$.data.records[0].universityId").value(Long.toString(universityId)))
                .andExpect(jsonPath("$.data.records[0].universityName").value("示例大学"))
                .andExpect(jsonPath("$.data.records[0].sourceYear").value(2025))
                .andExpect(jsonPath("$.data.records[0].enrollmentCount").value(50))
                .andExpect(jsonPath("$.data.records[0].admissionCount").value(35))
                .andExpect(jsonPath("$.data.records[0].historicalReference").value(true))
                .andExpect(jsonPath("$.data.records[0].description").value("专业描述"))
                .andExpect(jsonPath("$.data.records[0].groupDescription").value("医学类组"))
                .andExpect(jsonPath("$.data.records[0].universityImageUrl").value("https://cdn.example/logo.png"))
                .andExpect(jsonPath("$.data.records[0].universityProvinceName").value("辽宁"))
                .andExpect(jsonPath("$.data.records[0].universityCategory").value("医药"))
                .andExpect(jsonPath("$.data.records[0].universityNature").value("公办"))
                .andExpect(jsonPath("$.data.records[0].universityTags[0]").value("保研资格"))
                .andExpect(jsonPath("$.data.records[0].cityName").value("沈阳"))
                .andExpect(jsonPath("$.data.records[0].groupSubjectType").value("物理类"))
                .andExpect(jsonPath("$.data.records[0].groupSubjects[0]").value("物理"))
                .andExpect(jsonPath("$.data.records[0].groupRequirementType").value("必选2"))
                .andExpect(jsonPath("$.data.records[0].major").doesNotHaveJsonPath());
    }

    private AdmissionGroupQueryDTO captureQuery(String path) {
        ArgumentCaptor<AdmissionGroupQueryDTO> captor = ArgumentCaptor.forClass(AdmissionGroupQueryDTO.class);
        if (SEARCH_PATH.equals(path)) {
            verify(service).searchMajors(captor.capture());
        } else {
            verify(service).pageGroups(captor.capture());
        }
        return captor.getValue();
    }

    private static String[] catalogIds(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(Integer::toString).toArray(String[]::new);
    }
}
