package com.haifeng.app.controller.algorithm.admission;

import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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

    private AdmissionGroupQueryDTO captureQuery() {
        ArgumentCaptor<AdmissionGroupQueryDTO> captor = ArgumentCaptor.forClass(AdmissionGroupQueryDTO.class);
        verify(service).pageGroups(captor.capture());
        return captor.getValue();
    }
}
