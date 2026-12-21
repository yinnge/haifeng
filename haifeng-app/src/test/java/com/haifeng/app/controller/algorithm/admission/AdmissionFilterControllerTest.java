package com.haifeng.app.controller.algorithm.admission;

import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.GuestArchiveQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectEvaluationOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectFilterOptionsVO;
import com.haifeng.common.config.SecurityConfig;
import com.haifeng.common.exception.GlobalExceptionHandler;
import com.haifeng.common.security.JwtAuthenticationFilter;
import com.haifeng.common.util.JwtUtil;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(AdmissionFilterControllerTest.WebConfig.class)
class AdmissionFilterControllerTest {
    private static final String BASE_PATH = "/api/v1/app/admission";
    private static final String GROUP_PATH = BASE_PATH + "/group/page";
    private static final String SEARCH_PATH = BASE_PATH + "/major/search/page";
    private static final String SUBJECT_OPTIONS_PATH = BASE_PATH + "/subject-filter-options";
    private static final String CONSTRAINT_OPTIONS_PATH = BASE_PATH + "/constraint-filter-options";
    private static final String EVALUATION_OPTIONS_PATH = BASE_PATH + "/subject-evaluation-options";

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @MockBean private AdmissionQueryService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void bindsRepeatedAndIndexedFilterLists(String path) throws Exception {
        mvc.perform(pageRequest(path)
                        .param("requiredSubjects", "化学", "生物")
                        .param("includeConstraintCodes[0]", "COLOR")
                        .param("includeConstraintCodes[1]", "HEIGHT")
                        .param("excludeConstraintCodes", "VISION", "HEARING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        AdmissionGroupQueryDTO query = captureQuery(path);
        assertThat(query.getRequiredSubjects()).containsExactly("化学", "生物");
        assertThat(query.getIncludeConstraintCodes()).containsExactly("COLOR", "HEIGHT");
        assertThat(query.getExcludeConstraintCodes()).containsExactly("VISION", "HEARING");
        assertThat(query.isUnrestrictedSubjectsOnly()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void bindsUnrestrictedSubjectsOnly(String path) throws Exception {
        mvc.perform(pageRequest(path).param("unrestrictedSubjectsOnly", "true"))
                .andExpect(status().isOk());

        assertThat(captureQuery(path).isUnrestrictedSubjectsOnly()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void ignoresRetiredSubjectFilterParameter(String path) throws Exception {
        mvc.perform(pageRequest(path).param("subjectFilter", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        assertThat(BeanUtils.getPropertyDescriptor(AdmissionGroupQueryDTO.class, "subjectFilter")).isNull();
        AdmissionGroupQueryDTO query = captureQuery(path);
        assertThat(query.isUnrestrictedSubjectsOnly()).isFalse();
        assertThat(query.getRequiredSubjects()).isNullOrEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void rejectsListsOverTheirItemCountLimits(String path) throws Exception {
        expectBadRequest(pageRequest(path).param("requiredSubjects", "物理", "化学", "生物", "地理"));
        expectBadRequest(pageRequest(path).param("includeConstraintCodes", constraintCodes(51)));
        expectBadRequest(pageRequest(path).param("excludeConstraintCodes", constraintCodes(51)));
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void rejectsInvalidFilterValuesAndBinding(String path) throws Exception {
        expectBadRequest(pageRequest(path).param("unrestrictedSubjectsOnly", "not-a-boolean"));
        expectBadRequest(pageRequest(path).param("requiredSubjects", "科".repeat(11)));
        expectBadRequest(pageRequest(path).param("includeConstraintCodes", "X".repeat(51)));
        expectBadRequest(pageRequest(path).param("excludeConstraintCodes", "VISION", " "));
        expectBadRequest(pageRequest(path).param("requiredSubjects[256]", "化学"));
    }

    @Test
    void subjectOptionsAllowsAnonymousGetAndBindsGuestArchive() throws Exception {
        when(service.subjectFilterOptions(any(GuestArchiveQueryDTO.class))).thenReturn(
                new AdmissionSubjectFilterOptionsVO("3+1+2", "物理类", true, List.of("化学", "生物")));

        mvc.perform(get(SUBJECT_OPTIONS_PATH)
                        .param("gaokaoProvince", "广西")
                        .param("gaokaoYear", "2026")
                        .param("subjectType", "物理")
                        .param("secondSubjectType", "化学")
                        .param("thirdSubjectType", "生物"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.reformModel").value("3+1+2"))
                .andExpect(jsonPath("$.data.subjectCategory").value("物理类"))
                .andExpect(jsonPath("$.data.unrestrictedSubjectsAvailable").value(true))
                .andExpect(jsonPath("$.data.requiredSubjects", contains("化学", "生物")));

        ArgumentCaptor<GuestArchiveQueryDTO> captor = ArgumentCaptor.forClass(GuestArchiveQueryDTO.class);
        verify(service).subjectFilterOptions(captor.capture());
        GuestArchiveQueryDTO query = captor.getValue();
        assertThat(query.getGaokaoProvince()).isEqualTo("广西");
        assertThat(query.getGaokaoYear()).isEqualTo((short) 2026);
        assertThat(query.getSubjectType()).isEqualTo("物理");
        assertThat(query.getSecondSubjectType()).isEqualTo("化学");
        assertThat(query.getThirdSubjectType()).isEqualTo("生物");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1999", "not-a-year"})
    void subjectOptionsRejectsInvalidGuestArchiveYear(String year) throws Exception {
        expectBadRequest(get(SUBJECT_OPTIONS_PATH).param("gaokaoYear", year));
    }

    @Test
    void constraintOptionsAllowsAnonymousGetWithoutGuestArchive() throws Exception {
        when(service.constraintFilterOptions()).thenReturn(List.of(
                new AdmissionConstraintOptionVO("COLOR", "色盲不予录取", "体检", "HARD")));

        mvc.perform(get(CONSTRAINT_OPTIONS_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].code").value("COLOR"))
                .andExpect(jsonPath("$.data[0].name").value("色盲不予录取"))
                .andExpect(jsonPath("$.data[0].category").value("体检"))
                .andExpect(jsonPath("$.data[0].severity").value("HARD"));

        verify(service).constraintFilterOptions();
    }

    @Test
    void subjectEvaluationOptionsArePublicAndReturnOnlyRoundAndGrades() throws Exception {
        when(service.subjectEvaluationOptions()).thenReturn(
                new AdmissionSubjectEvaluationOptionsVO("第四轮", List.of("A+", "B")));

        mvc.perform(get(EVALUATION_OPTIONS_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.evaluationRound").value("第四轮"))
                .andExpect(jsonPath("$.data.evaluationGrades", contains("A+", "B")))
                .andExpect(jsonPath("$.data.disciplineName").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void evaluationGradesSupportPlusAndRoundIsNotARequestField(String path) throws Exception {
        mvc.perform(pageRequest(path).param("evaluationGrades", "A+", "A-").param("evaluationRound", "第五轮"))
                .andExpect(status().isOk());

        assertThat(captureQuery(path).getEvaluationGrades()).containsExactly("A+", "A-");
        assertThat(BeanUtils.getPropertyDescriptor(AdmissionGroupQueryDTO.class, "evaluationRound")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {GROUP_PATH, SEARCH_PATH})
    void evaluationGradesRejectUnknownValuesAndOversizedSelection(String path) throws Exception {
        expectBadRequest(pageRequest(path).param("evaluationGrades", "D"));
        expectBadRequest(pageRequest(path).param("evaluationGrades", "A+", "A", "A-", "B+", "B", "B-", "C+", "C", "C-", "A"));
    }

    @ParameterizedTest
    @ValueSource(strings = {SUBJECT_OPTIONS_PATH, CONSTRAINT_OPTIONS_PATH, EVALUATION_OPTIONS_PATH, SEARCH_PATH})
    void getOnlyPublicRoutesRejectAnonymousPost(String path) throws Exception {
        mvc.perform(post(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        verifyNoInteractions(service);
    }

    private void expectBadRequest(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(service);
    }

    private AdmissionGroupQueryDTO captureQuery(String path) {
        ArgumentCaptor<AdmissionGroupQueryDTO> captor = ArgumentCaptor.forClass(AdmissionGroupQueryDTO.class);
        if (GROUP_PATH.equals(path)) {
            verify(service).pageGroups(captor.capture());
        } else {
            verify(service).searchMajors(captor.capture());
        }
        return captor.getValue();
    }

    private static MockHttpServletRequestBuilder pageRequest(String path) {
        return get(path).param("batch", "本科批");
    }

    private static String[] constraintCodes(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "CODE_" + i).toArray(String[]::new);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({AdmissionQueryController.class, GlobalExceptionHandler.class, SecurityConfig.class})
    static class WebConfig {
        @Bean
        UrlBasedCorsConfigurationSource corsConfigurationSource() {
            return new UrlBasedCorsConfigurationSource();
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtUtil.class), mock(StringRedisTemplate.class));
        }
    }
}
