package com.haifeng.app.controller.algorithm.admission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionUniversityGroupMajorQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupMajorsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityPageVO;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdmissionQueryControllerTest {
    private static final String PATH = "/api/v1/app/admission/group/page";

    private final AdmissionQueryService service = mock(AdmissionQueryService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AdmissionQueryController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void bindsIndexedLocationsAndRepeatedUniversityFiltersFromGet() throws Exception {
        mvc.perform(get(PATH)
                        .param("batch", "本科批")
                        .param("gaokaoProvince", "广西")
                        .param("cityName", "旧城市名")
                        .param("locations[0].provinceName", "浙江")
                        .param("locations[0].cities", "杭州", "宁波")
                        .param("locations[1].provinceName", "上海")
                        .param("tags", "985", "211")
                        .param("famousUnion", "C9", "E9")
                        .param("nature", "公办", "民办")
                        .param("educationLevel", "本科")
                        .param("category", "综合", "理工")
                        .param("department", "教育部", "地方"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        AdmissionGroupQueryDTO dto = captureQuery();
        assertThat(dto.getBatch()).isEqualTo("本科批");
        assertThat(dto.getGaokaoProvince()).isEqualTo("广西");
        assertThat(dto.getCityName()).isEqualTo("旧城市名");
        assertThat(dto.getLocations()).hasSize(2);
        assertThat(dto.getLocations().get(0).getProvinceName()).isEqualTo("浙江");
        assertThat(dto.getLocations().get(0).getCities()).containsExactly("杭州", "宁波");
        assertThat(dto.getLocations().get(1).getProvinceName()).isEqualTo("上海");
        assertThat(dto.getLocations().get(1).getCities()).isNullOrEmpty();
        assertThat(dto.getTags()).containsExactly("985", "211");
        assertThat(dto.getFamousUnion()).containsExactly("C9", "E9");
        assertThat(dto.getNature()).containsExactly("公办", "民办");
        assertThat(dto.getEducationLevel()).containsExactly("本科");
        assertThat(dto.getCategory()).containsExactly("综合", "理工");
        assertThat(dto.getDepartment()).containsExactly("教育部", "地方");
        assertThat(dto.getSort()).isNull();
    }

    @Test
    void bindsPlanTypesAsMultiSelectList() throws Exception {
        mvc.perform(get(PATH).param("batch", "本科批")
                        .param("planTypes", "国家专项", "地方专项"))
                .andExpect(status().isOk());

        assertThat(captureQuery().getPlanTypes()).containsExactly("国家专项", "地方专项");
    }

    @Test
    void bindsIndexedOptionValuesWithoutTrimmingOrSplitting() throws Exception {
        mvc.perform(get(PATH).param("batch", "本科批")
                        .param("tags[0]", "特色,实验班")
                        .param("locations[0].provinceName", "北京市")
                        .param("locations[0].cities[0]", " 市辖区 "))
                .andExpect(status().isOk());

        AdmissionGroupQueryDTO dto = captureQuery();
        assertThat(dto.getTags()).containsExactly("特色,实验班");
        assertThat(dto.getLocations().get(0).getCities()).containsExactly(" 市辖区 ");
    }

    @ParameterizedTest
    @EnumSource(AdmissionGroupSort.class)
    void bindsSupportedSortValues(AdmissionGroupSort sort) throws Exception {
        mvc.perform(get(PATH).param("batch", "本科批").param("sort", sort.name()))
                .andExpect(status().isOk());

        assertThat(captureQuery().getSort()).isSameAs(sort);
    }

    @ParameterizedTest
    @CsvSource({
            "sort, UNKNOWN_SORT, sort, typeMismatch",
            "locations[0].cities, 杭州, locations[0].provinceName, NotBlank",
            "tags, ' ', tags[0], NotBlank"
    })
    void rejectsInvalidValuesBeforeCallingService(String parameter, String value, String field, String errorCode)
            throws Exception {
        mvc.perform(get(PATH).param("batch", "本科批").param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(result -> {
                    assertThat(result.getResolvedException()).isInstanceOfSatisfying(BindException.class, ex ->
                            assertThat(ex.getFieldErrors(field)).anySatisfy(error ->
                                    assertThat(error.getCode()).isEqualTo(errorCode)));
                });

        verifyNoInteractions(service);
    }

    @Test
    void rejectsIndexesBeyondBindingLimit() throws Exception {
        mvc.perform(get(PATH).param("batch", "本科批").param("locations[256].provinceName", "浙江"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void returnsUniversityPrioritySummaryWithUnwrappedGroupFields() throws Exception {
        AdmissionGroupPageVO group = AdmissionGroupPageVO.builder()
                .id(21)
                .universityName("示例大学")
                .groupCode("301")
                .groupName("第301组")
                .safetyLevel(new java.math.BigDecimal("0.80"))
                .levelShort("保")
                .build();
        Page<AdmissionUniversityPageVO> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(AdmissionUniversityPageVO.builder()
                .universityId(100L)
                .universityName("示例大学")
                .safetyLevel(new java.math.BigDecimal("0.80"))
                .levelShort("保")
                .admissionCountTotal(34L)
                .enrollmentCountTotal(30L)
                .representativeGroupId(21)
                .groups(List.of(AdmissionUniversityGroupVO.builder()
                        .group(group)
                        .matchedMajorCount(2)
                        .otherMajorCount(1)
                        .build()))
                .build()));
        when(service.pageUniversities(any(AdmissionGroupQueryDTO.class))).thenReturn(page);

        mvc.perform(get("/api/v1/app/admission/university/page")
                        .param("batch", "本科批")
                        .param("sort", "SAFETY_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].universityId").isString())
                .andExpect(jsonPath("$.data.records[0].universityId").value("100"))
                .andExpect(jsonPath("$.data.records[0].universityName").value("示例大学"))
                .andExpect(jsonPath("$.data.records[0].admissionCountTotal").value(34))
                .andExpect(jsonPath("$.data.records[0].enrollmentCountTotal").value(30))
                .andExpect(jsonPath("$.data.records[0].groups[0].id").value(21))
                .andExpect(jsonPath("$.data.records[0].groups[0].groupCode").value("301"))
                .andExpect(jsonPath("$.data.records[0].groups[0].matchedMajorCount").value(2))
                .andExpect(jsonPath("$.data.records[0].groups[0].otherMajorCount").value(1))
                .andExpect(jsonPath("$.data.records[0].groups[0].group").doesNotHaveJsonPath());
    }

    @Test
    void bindsUniversityGroupMajorsQueryAndSplitsMatchedAndOther() throws Exception {
        when(service.universityGroupMajors(any(AdmissionUniversityGroupMajorQueryDTO.class)))
                .thenReturn(AdmissionUniversityGroupMajorsVO.builder()
                        .groupId(7)
                        .matched(List.of(AdmissionMajorPageVO.builder()
                                .id(11).majorCode("A").majorName("数学").build()))
                        .other(List.of(AdmissionMajorPageVO.builder()
                                .id(12).majorCode("B").majorName("物理").build()))
                        .build());

        mvc.perform(get("/api/v1/app/admission/university/group/majors")
                        .param("batch", "本科批")
                        .param("groupId", "7")
                        .param("majorName", "数"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groupId").value(7))
                .andExpect(jsonPath("$.data.matched[0].majorName").value("数学"))
                .andExpect(jsonPath("$.data.other[0].majorName").value("物理"));

        ArgumentCaptor<AdmissionUniversityGroupMajorQueryDTO> captor =
                ArgumentCaptor.forClass(AdmissionUniversityGroupMajorQueryDTO.class);
        verify(service).universityGroupMajors(captor.capture());
        assertThat(captor.getValue().getGroupId()).isEqualTo(7);
        assertThat(captor.getValue().getMajorName()).isEqualTo("数");
    }

    @Test
    void rejectsUniversityGroupMajorsWithoutGroupId() throws Exception {
        mvc.perform(get("/api/v1/app/admission/university/group/majors").param("batch", "本科批"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    private AdmissionGroupQueryDTO captureQuery() {
        ArgumentCaptor<AdmissionGroupQueryDTO> captor = ArgumentCaptor.forClass(AdmissionGroupQueryDTO.class);
        verify(service).pageGroups(captor.capture());
        return captor.getValue();
    }
}
