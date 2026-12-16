package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AdmissionMajorSearchMapperTest {
    private static final MybatisConfiguration CONFIGURATION = new MybatisConfiguration();
    private static final String TIE_BREAKERS = "g.year DESC, g.id ASC, m.id ASC";

    static {
        CONFIGURATION.addMapper(AdmissionMajorSearchMapper.class);
    }

    @Test
    void countAndBothSelectsShareTheSameBaseAndRowLevelCatalogFilters() {
        AdmissionGroupCriteria criteria = criteriaBuilder()
                .locations(List.of(new AdmissionGroupCriteria.Location("浙江", List.of("杭州"))))
                .subjectFilter(true).userSubjects("{物理,化学}")
                .catalogMajorIds(List.of(101L, 102L)).build();
        BoundSql count = boundSql("countByCondition", criteria);
        BoundSql candidates = boundSql("selectCandidatesByCondition", criteria);
        BoundSql page = boundSql("selectPageByCondition", criteria);

        String countSql = sql(count);
        String body = countSql.substring(countSql.indexOf(" FROM t_admission_group g"));
        assertThat(sql(candidates)).endsWith(body + " ORDER BY major_admission_count DESC NULLS LAST, " + TIE_BREAKERS);
        assertThat(sql(page)).isEqualTo(sql(candidates) + " LIMIT ? OFFSET ?");
        assertThat(body).contains("JOIN t_admission_major_score m ON m.group_id = g.id",
                        "LEFT JOIN t_universities u ON u.id = g.university_id AND u.status = 1",
                        "g.province = ? AND g.batch = ANY(?::text[]) AND g.year BETWEEN ? AND ? AND g.is_deleted = FALSE",
                        "g.subjects && ?::text[]", "u.province_name = ?", "u.city_name = ANY(?)",
                        "m.is_deleted = FALSE", "m.major_id IN (SELECT id FROM selected_catalog_major)",
                        "m.major_id IS NULL AND m.major_name IN (SELECT unique_name FROM selected_catalog_major)")
                .doesNotContain("EXISTS", "major_code", "history", "ORDER BY");
        assertThat(sql(candidates)).contains("SELECT m.id, m.group_id, g.year AS source_year, g.batch,",
                        "WHERE h.entry ->> 'year' = g.year::text", "AS major_admission_count")
                .doesNotContain("m.*", "g.*");
        assertThat(properties(candidates)).isEqualTo(properties(count));
        assertThat(properties(page)).hasSize(properties(count).size() + 2).endsWith("size", "offset");
        assertThat(properties(page).subList(0, properties(count).size())).isEqualTo(properties(count));
    }

    @ParameterizedTest
    @CsvSource({
            "ADMISSION_COUNT_ASC, major_admission_count ASC NULLS LAST",
            "ADMISSION_COUNT_DESC, major_admission_count DESC NULLS LAST",
            "RECOMMENDATION_RATE_ASC, u.recommendation_rate ASC NULLS LAST",
            "RECOMMENDATION_RATE_DESC, u.recommendation_rate DESC NULLS LAST",
            "SAFETY_ASC, ''",
            "SAFETY_DESC, ''"
    })
    void databaseSortsAreDeterministicAndCountOmitsSortOnlyWork(AdmissionGroupSort sort, String primaryOrder) {
        AdmissionGroupCriteria criteria = criteriaBuilder().sort(sort).catalogMajorIds(List.of()).build();
        String page = sql(boundSql("selectPageByCondition", criteria));
        String candidates = sql(boundSql("selectCandidatesByCondition", criteria));
        String count = sql(boundSql("countByCondition", criteria));
        String order = " ORDER BY " + (primaryOrder.isEmpty() ? "" : primaryOrder + ", ") + TIE_BREAKERS;

        assertThat(page).endsWith(order + " LIMIT ? OFFSET ?").doesNotContain("selected_catalog_major");
        assertThat(candidates).endsWith(order).doesNotContain("selected_catalog_major");
        assertThat(count).startsWith("SELECT COUNT(*) FROM t_admission_group g")
                .doesNotContain("LEFT JOIN t_universities", "history", "ORDER BY", "LIMIT", "OFFSET", "selected_catalog_major");
        if (sort.isRecommendationRate()) {
            assertThat(page).contains("LEFT JOIN t_universities");
        } else {
            assertThat(page).doesNotContain("LEFT JOIN t_universities");
        }
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder criteriaBuilder() {
        return AdmissionGroupCriteria.builder().province("广西").batchAliases("{本科批,本科一批}")
                .startYear((short) 2023).endYear((short) 2025);
    }

    private static BoundSql boundSql(String method, AdmissionGroupCriteria criteria) {
        return CONFIGURATION.getMappedStatement(AdmissionMajorSearchMapper.class.getName() + "." + method)
                .getBoundSql(Map.of("criteria", criteria, "size", 10, "offset", 0L));
    }

    private static List<String> properties(BoundSql boundSql) {
        return boundSql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList();
    }

    private static String sql(BoundSql boundSql) {
        return boundSql.getSql().strip().replaceAll("\\s+", " ");
    }
}
