package com.haifeng.app.controller.university;

import com.haifeng.app.service.university.UniversityService;
import com.haifeng.app.vo.university.UniversityFilterOptionsVO;
import com.haifeng.common.config.SecurityConfig;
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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(UniversityFilterOptionsControllerTest.WebConfig.class)
class UniversityFilterOptionsControllerTest {

    private static final String PATH = "/api/v1/app/university/filter-options";

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter securityFilterChain;
    @MockBean private UniversityService universityService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @Test
    void filterOptions_allowsAnonymousGetAndReturnsDropdowns() throws Exception {
        when(universityService.filterOptions()).thenReturn(UniversityFilterOptionsVO.builder()
                .locations(List.of(new UniversityFilterOptionsVO.Location("北京市", List.of("北京市"))))
                .tags(List.of("985"))
                .famousUnion(List.of("C9"))
                .nature(List.of("公办"))
                .educationLevel(List.of("本科"))
                .category(List.of("综合"))
                .department(List.of("教育部"))
                .build());

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.locations[0].provinceName").value("北京市"))
                .andExpect(jsonPath("$.data.locations[0].cities[0]").value("北京市"))
                .andExpect(jsonPath("$.data.tags[0]").value("985"))
                .andExpect(jsonPath("$.data.famousUnion[0]").value("C9"))
                .andExpect(jsonPath("$.data.nature[0]").value("公办"))
                .andExpect(jsonPath("$.data.educationLevel[0]").value("本科"))
                .andExpect(jsonPath("$.data.category[0]").value("综合"))
                .andExpect(jsonPath("$.data.department[0]").value("教育部"));
    }

    @Test
    void filterOptions_doesNotMakeOtherMethodsOrUniversityDetailPublic() throws Exception {
        mockMvc.perform(post(PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/app/university/1/detail")).andExpect(status().isUnauthorized());
        verifyNoInteractions(universityService);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({UniversityController.class, SecurityConfig.class})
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
