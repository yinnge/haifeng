package com.haifeng.app.controller.major;

import com.haifeng.app.dto.major.MajorOptionQueryDTO;
import com.haifeng.app.service.major.MajorService;
import com.haifeng.app.vo.major.MajorCategoryStatVO;
import com.haifeng.app.vo.major.MajorOptionVO;
import com.haifeng.common.config.SecurityConfig;
import com.haifeng.common.exception.GlobalExceptionHandler;
import com.haifeng.common.security.JwtAuthenticationFilter;
import com.haifeng.common.util.JwtUtil;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(MajorCatalogControllerTest.WebConfig.class)
class MajorCatalogControllerTest {

    private static final String BASE_PATH = "/api/v1/app/major";
    private static final String OPTIONS_PATH = BASE_PATH + "/options";
    private static final String STATS_PATH = BASE_PATH + "/category-stats";

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @MockBean private MajorService majorService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @Test
    void optionsAllowsAnonymousGetAndSerializesOnlyTheProjectionWithStringId() throws Exception {
        MajorOptionQueryDTO query = new MajorOptionQueryDTO();
        query.setMajorType("职业本科");
        query.setMajorCategory("工学");
        query.setKeyword("机电");
        when(majorService.listOptions(query)).thenReturn(List.of(
                new MajorOptionVO(9007199254740993L, "机电工程", "工学")));

        mockMvc.perform(get(OPTIONS_PATH).param("majorType", "职业本科")
                        .param("majorCategory", "工学").param("keyword", "机电"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0]", aMapWithSize(3)))
                .andExpect(jsonPath("$.data[0].id").isString())
                .andExpect(jsonPath("$.data[0].id").value("9007199254740993"))
                .andExpect(jsonPath("$.data[0].majorName").value("机电工程"))
                .andExpect(jsonPath("$.data[0].majorCategory").value("工学"));
    }

    @Test
    void categoryStatsAllowsAnonymousRequestsWithOrWithoutType() throws Exception {
        when(majorService.categoryStats(null)).thenReturn(List.of(new MajorCategoryStatVO("工学", 4)));
        when(majorService.categoryStats("职业本科")).thenReturn(List.of());

        mockMvc.perform(get(STATS_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].majorCategory").value("工学"))
                .andExpect(jsonPath("$.data[0].count").value(4));
        mockMvc.perform(get(STATS_PATH).param("majorType", "职业本科"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void optionsRejectsAnOverlongKeywordBeforeCallingService() throws Exception {
        mockMvc.perform(get(OPTIONS_PATH).param("majorType", "本科").param("keyword", "学".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("专业名称关键词最长50个字符"));
        verifyNoInteractions(majorService);
    }

    @Test
    void optionsDoesNotOpenOtherMethodsOrProtectedMajorRoutes() throws Exception {
        mockMvc.perform(post(OPTIONS_PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE_PATH + "/1/detail")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE_PATH + "/ranking")).andExpect(status().isUnauthorized());
        verifyNoInteractions(majorService);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({MajorController.class, GlobalExceptionHandler.class, SecurityConfig.class})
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
