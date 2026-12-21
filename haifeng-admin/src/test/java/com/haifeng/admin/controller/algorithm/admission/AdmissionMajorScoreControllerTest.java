package com.haifeng.admin.controller.algorithm.admission;

import com.haifeng.admin.dto.algorithm.admission.AdmissionMajorScoreAddDTO;
import com.haifeng.admin.service.algorithm.admission.AdmissionMajorScoreService;
import com.haifeng.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdmissionMajorScoreControllerTest {

    private static final String URL = "/api/v1/admin/algorithm/admission/major-score";

    private AdmissionMajorScoreService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(AdmissionMajorScoreService.class);
        mvc = MockMvcBuilders.standaloneSetup(new AdmissionMajorScoreController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0.75", "5000.0", "2147483648", "\"5000元/年\"", "\"5000\"", "true"})
    void addRejectsInvalidTuitionBeforeService(String tuition) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(requestBody(tuition)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(AdmissionMajorScoreAddDTO.TUITION_RANGE_MESSAGE));

        verifyNoInteractions(service);
    }

    @Test
    void updateDoesNotTruncateFractionalTuition() throws Exception {
        mvc.perform(put(URL + "/5").contentType(MediaType.APPLICATION_JSON).content(requestBody("5000.9")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value(AdmissionMajorScoreAddDTO.TUITION_RANGE_MESSAGE));

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "2147483647"})
    void addPassesNullOrExactIntegerToService(String tuition) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(requestBody(tuition)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<AdmissionMajorScoreAddDTO> captor = ArgumentCaptor.forClass(AdmissionMajorScoreAddDTO.class);
        verify(service).add(captor.capture());
        assertThat(captor.getValue().getTuition()).isEqualTo("null".equals(tuition) ? null : Integer.valueOf(tuition));
    }

    private String requestBody(String tuition) {
        return """
                {"groupId":10,"year":2025,"majorCode":"080901","majorName":"计算机科学与技术","tuition":%s}
                """.formatted(tuition);
    }
}
