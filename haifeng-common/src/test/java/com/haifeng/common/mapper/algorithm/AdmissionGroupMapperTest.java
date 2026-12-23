package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.haifeng.common.config.StringListTypeHandler;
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

class AdmissionGroupMapperTest {
    private static final MybatisConfiguration CONFIGURATION = new MybatisConfiguration();
    private static final String TIE_BREAKERS = "g.year DESC, g.min_rank ASC NULLS LAST, g.id ASC";

    static {
        CONFIGURATION.addMapper(AdmissionGroupMapper.class);
    }

    @Test
    void pageCandidatesAndCountUseTheSameCombinedFiltersAndArrayBindings() {
        AdmissionGroupCriteria criteria = criteriaBuilder()
                .locations(List.of(new AdmissionGroupCriteria.Location("浙江", List.of("杭州", "宁波")),
                        new AdmissionGroupCriteria.Location("上海", List.of())))
                .cityName("旧城市名")
                .universityName("大学")
                .groupName("工科")
                .enrollmentCode("1001")
                .tags(List.of("985", "211"))
                .famousUnion(List.of("C9"))
                .nature(List.of("公办"))
                .educationLevel(List.of("本科"))
                .category(List.of("综合"))
                .department(List.of("教育部"))
                .build();

        BoundSql count = boundSql("countByCondition", criteria);
        BoundSql candidates = boundSql("selectCandidatesByCondition", criteria);
        BoundSql page = boundSql("selectPageByCondition", criteria);

        String countBody = fromThroughWhere(sql(count));
        assertThat(fromThroughWhere(sql(candidates))).isEqualTo(countBody);
        assertThat(fromThroughWhere(sql(page))).isEqualTo(countBody);
        assertThat(sql(count)).startsWith("SELECT COUNT(*) FROM")
                .doesNotContain("enrollment_count", "ORDER BY", "LIMIT", "OFFSET");
        assertThat(sql(candidates)).startsWith("SELECT g.id, g.year, g.batch FROM")
                .endsWith("ORDER BY g.enrollment_count DESC NULLS LAST, " + TIE_BREAKERS);
        assertThat(sql(page)).startsWith("SELECT g.* FROM")
                .endsWith("ORDER BY g.enrollment_count DESC NULLS LAST, " + TIE_BREAKERS + " LIMIT ? OFFSET ?");

        assertThat(countBody).contains(
                "LEFT JOIN t_universities u ON u.id = g.university_id AND u.status = 1",
                "g.province = ? AND g.batch = ANY(?::text[]) AND g.year BETWEEN ? AND ? AND g.is_deleted = FALSE",
                "g.university_name LIKE '%' || ? || '%'",
                "g.group_name LIKE '%' || ? || '%'",
                "g.enrollment_code LIKE '%' || ? || '%'",
                "u.tags && ?", "u.famous_union && ?", "u.nature = ANY(?)", "u.education_level = ANY(?)",
                "u.category = ANY(?)", "u.department = ANY(?)",
                "AND EXISTS ( SELECT 1 FROM t_admission_major_score sm WHERE sm.group_id = g.id AND sm.is_deleted = FALSE AND CASE",
                "WHEN sm.subjects IN (ARRAY['文科'], ARRAY['理科']) THEN",
                "AND ?::text[] @> sm.subjects WHEN sm.requirement_type = '不限' THEN TRUE",
                "cardinality(sm.subjects) = CASE sm.requirement_type",
                "sm.subjects <@ ?::text[]",
                "COUNT(DISTINCT s.subject)",
                "WHEN sm.requirement_type IN ('2选1', '3选1') THEN sm.subjects && ?::text[]",
                "ELSE ?::text[] @> sm.subjects END")
                .doesNotContain("g.city_name", "旧城市名", "WHEN sm.subjects IS NULL");
        assertThat(countBody).containsPattern(
                "AND \\( *\\(u\\.province_name = \\? AND u\\.city_name = ANY\\(\\?\\) *\\)"
                        + " OR \\(u\\.province_name = \\? *\\) *\\)");

        List<String> countParameters = properties(count);
        assertThat(properties(candidates)).containsExactlyElementsOf(countParameters);
        assertThat(properties(page)).hasSize(countParameters.size() + 2).endsWith("size", "offset");
        assertThat(properties(page).subList(0, countParameters.size())).isEqualTo(countParameters);
        assertThat(count.getParameterMappings().stream()
                .filter(mapping -> mapping.getTypeHandler() instanceof StringListTypeHandler)
                .map(ParameterMapping::getProperty).toList())
                .hasSize(7)
                .contains("criteria.tags", "criteria.famousUnion", "criteria.nature", "criteria.educationLevel",
                        "criteria.category", "criteria.department")
                .anyMatch(property -> property.endsWith(".cities"));
    }

    @Test
    void selectedCatalogIdsUseTheSameGroupExistsForEveryQuery() {
        AdmissionGroupCriteria criteria = criteriaBuilder().catalogMajorIds(List.of(101L, 102L)).build();
        String count = sql(boundSql("countByCondition", criteria));
        String page = sql(boundSql("selectPageByCondition", criteria));
        String candidates = sql(boundSql("selectCandidatesByCondition", criteria));
        String cte = count.substring(0, count.indexOf("SELECT COUNT(*)"));
        assertThat(cte).startsWith("WITH selected_catalog_major AS (")
                .contains("other.major_name = catalog.major_name AND other.id != catalog.id", "catalog.status = 1")
                .containsPattern("AND catalog\\.id IN \\( *\\? *, *\\? *\\)")
                .doesNotContain("other.status", "major_code", "101", "102");
        assertThat(page).startsWith(cte + "SELECT g.*");
        assertThat(candidates).startsWith(cte + "SELECT g.id, g.year, g.batch");

        String where = count.substring(count.indexOf(" WHERE g.province"));
        assertThat(page).contains(where + " ORDER BY");
        assertThat(candidates).contains(where + " ORDER BY");
        assertThat(where).contains("AND EXISTS ( SELECT 1 FROM t_admission_major_score m",
                "m.group_id = g.id AND m.is_deleted = FALSE",
                "m.major_id IN (SELECT id FROM selected_catalog_major)",
                "m.major_id IS NULL AND m.major_name IN (SELECT unique_name FROM selected_catalog_major)",
                "m.extra_major_names && ARRAY(SELECT any_name::text FROM selected_catalog_major)")
                .doesNotContain("major_code");
        assertThat(boundSql("countByCondition", criteria).getParameterMappings()).hasSize(10);

        String empty = sql(boundSql("countByCondition", criteriaBuilder().catalogMajorIds(List.of()).build()));
        assertThat(empty).startsWith("SELECT COUNT(*) FROM t_admission_group g")
                .doesNotContain("selected_catalog_major");
    }

    @Test
    void planTypesFilterUsesArrayBindingAcrossPageCandidatesAndCount() {
        AdmissionGroupCriteria criteria = criteriaBuilder().planTypes(List.of("国家专项", "地方专项")).build();
        for (String statement : List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition")) {
            BoundSql query = boundSql(statement, criteria);
            assertThat(sql(query)).contains("g.plan_type = ANY(?)");
            assertThat(query.getParameterMappings().stream()
                    .filter(mapping -> mapping.getProperty().equals("criteria.planTypes"))
                    .map(mapping -> mapping.getTypeHandler() instanceof StringListTypeHandler)
                    .toList())
                    .containsExactly(true);
        }
        assertThat(sql(boundSql("countByCondition", criteriaBuilder().build())))
                .doesNotContain("g.plan_type");
    }

    @Test
    void subjectCategoryFilterIsBoundAsArrayForEveryQueryAndOmittedWhenUnknown() {
        AdmissionGroupCriteria criteria = criteriaBuilder().subjectCategories(List.of("物理类", "不分文理")).build();
        for (String statement : List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition")) {
            BoundSql query = boundSql(statement, criteria);
            assertThat(sql(query)).contains("g.is_deleted = FALSE AND g.subject_type = ANY(?)")
                    .doesNotContain("物理类", "不分文理");
            assertThat(query.getParameterMappings().stream()
                    .filter(mapping -> mapping.getTypeHandler() instanceof StringListTypeHandler)
                    .map(ParameterMapping::getProperty).toList())
                    .containsExactly("criteria.subjectCategories");
        }

        for (List<String> unknown : java.util.Arrays.asList(null, List.<String>of())) {
            String count = sql(boundSql("countByCondition", criteriaBuilder().subjectCategories(unknown).build()));
            assertThat(count).doesNotContain("subject_type");
        }
    }

    @Test
    void requiredSubjectsAndAllDetailPredicatesAreBoundOnTheSameRows() {
        AdmissionGroupCriteria criteria = criteriaBuilder().requiredSubjects(List.of("物理", "化学"))
                .catalogMajorIds(List.of(101L)).includeConstraintNames(List.of("限制甲", "限制乙"))
                .excludeConstraintNames(List.of("限制丙")).build();
        for (String statement : List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition")) {
            BoundSql query = boundSql(statement, criteria);
            assertThat(sql(query)).contains("AND sm.requirement_type IN ('必选1', '必选2', '必选3')",
                    "AND sm.subjects @> ?", "AND EXISTS ( SELECT 1 FROM t_admission_major_score sm",
                    "m.extra_major_names && ARRAY(SELECT any_name::text FROM selected_catalog_major)))"
                            + " AND m.constraints && ? AND NOT COALESCE(m.constraints && ?, FALSE) )")
                    .doesNotContain("限制甲", "限制乙", "限制丙");
            assertThat(query.getParameterMappings().stream()
                    .filter(mapping -> mapping.getTypeHandler() instanceof StringListTypeHandler)
                    .map(ParameterMapping::getProperty).toList())
                    .containsExactly("criteria.requiredSubjects", "criteria.includeConstraintNames", "criteria.excludeConstraintNames");
        }
    }

    @ParameterizedTest
    @CsvSource(value = {"null, null", "0, null", "null, 0", "1000, 2000"}, nullValues = "null")
    void tuitionBoundsUseBoundParametersInTheActiveDetailExists(Integer minTuition, Integer maxTuition) {
        AdmissionGroupCriteria criteria = criteriaBuilder().minTuition(minTuition).maxTuition(maxTuition).build();
        for (String method : List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition")) {
            BoundSql query = boundSql(method, criteria);
            String groupWhere = fromThroughWhere(sql(query));
            if (minTuition == null && maxTuition == null) {
                assertThat(groupWhere).doesNotContain("m.tuition");
            } else {
                assertThat(groupWhere).contains("AND EXISTS ( SELECT 1 FROM t_admission_major_score m"
                        + " WHERE m.group_id = g.id AND m.is_deleted = FALSE", "m.tuition IS NOT NULL");
            }
            if (minTuition == null) {
                assertThat(groupWhere).doesNotContain("m.tuition >=");
                assertThat(properties(query)).doesNotContain("criteria.minTuition");
            } else {
                assertThat(groupWhere).contains("m.tuition >= ?");
                assertThat(properties(query)).containsOnlyOnce("criteria.minTuition");
            }
            if (maxTuition == null) {
                assertThat(groupWhere).doesNotContain("m.tuition <=");
                assertThat(properties(query)).doesNotContain("criteria.maxTuition");
            } else {
                assertThat(groupWhere).contains("m.tuition <= ?");
                assertThat(properties(query)).containsOnlyOnce("criteria.maxTuition");
            }
        }
    }

    @Test
    void unrestrictedSubjectsAndExclusionsDoNotNeedCatalogSelection() {
        AdmissionGroupCriteria criteria = criteriaBuilder().unrestrictedSubjectsOnly(true)
                .excludeConstraintNames(List.of("限制甲")).build();
        BoundSql query = boundSql("countByCondition", criteria);
        assertThat(sql(query)).contains("WHEN sm.subjects IN (ARRAY['文科'], ARRAY['理科']) THEN",
                "WHEN sm.requirement_type = '不限' THEN TRUE ELSE FALSE END",
                "AND EXISTS ( SELECT 1 FROM t_admission_major_score m",
                "AND NOT COALESCE(m.constraints && ?, FALSE)")
                .doesNotContain("cardinality", "selected_catalog_major");
    }

    @Test
    void emptyLocationFilterKeepsLegacyCityEvenWhenOtherUniversityFiltersRequireAJoin() {
        AdmissionGroupCriteria criteria = criteriaBuilder()
                .cityName("杭州")
                .locations(List.of())
                .tags(List.of("211"))
                .famousUnion(List.of())
                .build();

        for (String statement : List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition")) {
            BoundSql query = boundSql(statement, criteria);
            assertThat(sql(query)).contains("LEFT JOIN t_universities", "g.city_name LIKE '%' || ? || '%'", "u.tags && ?")
                    .doesNotContain("u.province_name", "u.city_name", "u.famous_union", "杭州");
            assertThat(properties(query)).contains("criteria.cityName");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "ENROLLMENT_COUNT_ASC, g.enrollment_count ASC NULLS LAST",
            "ENROLLMENT_COUNT_DESC, g.enrollment_count DESC NULLS LAST",
            "ADMISSION_COUNT_ASC, g.enrollment_count ASC NULLS LAST",
            "ADMISSION_COUNT_DESC, g.enrollment_count DESC NULLS LAST",
            "RECOMMENDATION_RATE_ASC, u.recommendation_rate ASC NULLS LAST",
            "RECOMMENDATION_RATE_DESC, u.recommendation_rate DESC NULLS LAST",
            "SAFETY_ASC, ''",
            "SAFETY_DESC, ''"
    })
    void pageAndCandidatesShareNullsLastOrderingAndCountOmitsSortOnlyJoin(AdmissionGroupSort sort, String primaryOrder) {
        AdmissionGroupCriteria criteria = criteriaBuilder().sort(sort).build();
        String order = "ORDER BY " + (primaryOrder.isEmpty() ? "" : primaryOrder + ", ") + TIE_BREAKERS;

        String page = sql(boundSql("selectPageByCondition", criteria));
        String candidates = sql(boundSql("selectCandidatesByCondition", criteria));
        String count = sql(boundSql("countByCondition", criteria));
        assertThat(page).endsWith(order + " LIMIT ? OFFSET ?");
        assertThat(candidates).endsWith(order);
        if (sort.isRecommendationRate()) {
            assertThat(page).contains("LEFT JOIN t_universities");
            assertThat(candidates).contains("LEFT JOIN t_universities");
        } else {
            assertThat(page).doesNotContain("JOIN");
            assertThat(candidates).doesNotContain("JOIN");
        }
        assertThat(count).doesNotContain("JOIN", "enrollment_count", "ORDER BY", "LIMIT", "OFFSET");
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder criteriaBuilder() {
        return AdmissionGroupCriteria.builder()
                .province("广西").batchAliases("{本科批,本科一批}").startYear((short) 2023).endYear((short) 2025)
                .userSubjects("{物理,化学,生物}").groupSubjects("{物理,化学,生物,政治,历史,地理}");
    }

    private static BoundSql boundSql(String method, AdmissionGroupCriteria criteria) {
        return CONFIGURATION.getMappedStatement(AdmissionGroupMapper.class.getName() + "." + method)
                .getBoundSql(Map.of("criteria", criteria, "size", 10, "offset", 0L));
    }

    private static List<String> properties(BoundSql boundSql) {
        return boundSql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList();
    }

    private static String sql(BoundSql boundSql) {
        return boundSql.getSql().strip().replaceAll("\\s+", " ");
    }

    private static String fromThroughWhere(String sql) {
        int orderBy = sql.indexOf(" ORDER BY ");
        return sql.substring(sql.indexOf(" FROM "), orderBy < 0 ? sql.length() : orderBy);
    }
}
