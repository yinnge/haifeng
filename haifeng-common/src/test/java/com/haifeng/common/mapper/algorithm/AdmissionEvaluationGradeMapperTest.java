package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.university.SubjectEvaluationMapper;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AdmissionEvaluationGradeMapperTest {
    private static final MybatisConfiguration CONFIGURATION = new MybatisConfiguration();
    private static final List<Class<?>> ADMISSION_MAPPERS = List.of(AdmissionGroupMapper.class, AdmissionMajorSearchMapper.class);
    private static final List<String> ADMISSION_METHODS = List.of("countByCondition", "selectCandidatesByCondition", "selectPageByCondition");

    static {
        ADMISSION_MAPPERS.forEach(CONFIGURATION::addMapper);
        CONFIGURATION.addMapper(SubjectEvaluationMapper.class);
    }

    @Test
    void allAdmissionStatementsMatchAnySelectedGradeWithAUniversityLevelExists() {
        AdmissionGroupCriteria criteria = criteriaBuilder()
                .evaluationRound("第四轮").evaluationGrades(List.of("A+", "B-"))
                .build();

        for (Class<?> mapper : ADMISSION_MAPPERS) {
            for (String method : ADMISSION_METHODS) {
                BoundSql query = admissionSql(mapper, method, criteria);
                assertThat(sql(query)).containsOnlyOnce("AND EXISTS ( SELECT 1 FROM t_subject_evaluation e")
                        .contains("JOIN t_universities evaluated_university ON evaluated_university.id = e.university_id"
                                + " AND evaluated_university.status = 1 WHERE e.university_id = g.university_id"
                                + " AND e.status = 1 AND e.evaluation_round = ?")
                        .containsPattern("e\\.evaluation_grade IN \\( *\\? *, *\\? *\\)")
                        .doesNotContain("LEFT JOIN t_universities", "第四轮", "A+", "B-");
                assertThat(properties(query)).containsOnlyOnce("criteria.evaluationRound");
                assertThat(properties(query).stream().filter(query::hasAdditionalParameter)
                        .map(query::getAdditionalParameter).toList()).containsExactly("A+", "B-");
            }
        }
    }

    @Test
    void aConfiguredRoundAloneOrAnEmptyGradeListDoesNotChangeAnyAdmissionQuery() {
        for (Class<?> mapper : ADMISSION_MAPPERS) {
            for (String method : ADMISSION_METHODS) {
                BoundSql baseline = admissionSql(mapper, method, criteriaBuilder().build());
                assertThat(sql(baseline)).doesNotContain("t_subject_evaluation", "t_universities");
                for (AdmissionGroupCriteria criteria : List.of(
                        criteriaBuilder().evaluationRound("第四轮").build(),
                        criteriaBuilder().evaluationRound("第四轮").evaluationGrades(List.of()).build())) {
                    BoundSql query = admissionSql(mapper, method, criteria);
                    assertThat(sql(query)).isEqualTo(sql(baseline));
                    assertThat(properties(query)).isEqualTo(properties(baseline));
                }
            }
        }
    }

    @Test
    void gradeOptionsSelectDistinctGradesOfPublishedUniversitiesWithoutAdmissionScope() {
        BoundSql query = CONFIGURATION.getMappedStatement(SubjectEvaluationMapper.class.getName() + ".selectAdmissionGrades")
                .getBoundSql(Map.of("evaluationRound", "第四轮"));

        assertThat(sql(query)).isEqualTo("SELECT DISTINCT e.evaluation_grade FROM t_subject_evaluation e"
                + " JOIN t_universities u ON u.id = e.university_id AND u.status = 1"
                + " WHERE e.evaluation_round = ? AND e.status = 1");
        assertThat(properties(query)).containsExactly("evaluationRound");
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder criteriaBuilder() {
        return AdmissionGroupCriteria.builder().province("广西").batchAliases("{本科批}")
                .startYear((short) 2023).endYear((short) 2025).userSubjects("{物理,化学,生物}");
    }

    private static BoundSql admissionSql(Class<?> mapper, String method, AdmissionGroupCriteria criteria) {
        return CONFIGURATION.getMappedStatement(mapper.getName() + "." + method)
                .getBoundSql(Map.of("criteria", criteria, "size", 10, "offset", 0L));
    }

    private static List<String> properties(BoundSql boundSql) {
        return boundSql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList();
    }

    private static String sql(BoundSql boundSql) {
        return boundSql.getSql().strip().replaceAll("\\s+", " ");
    }
}
