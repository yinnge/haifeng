package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorSearchCandidate;
import com.haifeng.common.mapper.university.SubjectEvaluationMapper;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Run against a disposable local Postgres with POSTGRES_DB=admission_mapper_test and trust auth.
// Tables are temporary; the migration function is installed in a private schema and rolled back with the fixture.
@EnabledIfEnvironmentVariable(named = AdmissionGroupMapperPostgresTest.TEST_URL,
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/admission_mapper_test")
class AdmissionGroupMapperPostgresTest {
    static final String TEST_URL = "HAIFENG_ADMISSION_TEST_JDBC_URL";
    private static final Path ENROLLMENT_MIGRATION = Path.of("haifeng-admin", "src", "main", "resources", "db",
            "migration", "V93__admission_group_enrollment_count.sql");
    private static final Pattern ENROLLMENT_FUNCTION = Pattern.compile(
            "(?is)\\bCREATE\\s+(?:OR\\s+REPLACE\\s+)?FUNCTION\\s+fn_admission_enrollment_count\\s*\\(.*?"
                    + "(\\$[a-z_0-9]*\\$).*?\\1\\s*;");

    @Test
    void appliesFiltersAndSortsTheSameRowsForCountCandidatesAndEachPage() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            AdmissionGroupMapper mapper = session.getMapper(AdmissionGroupMapper.class);

            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.RECOMMENDATION_RATE_ASC), 2, 1, 3);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.RECOMMENDATION_RATE_DESC), 1, 2, 3);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.ENROLLMENT_COUNT_ASC), 3, 1, 2);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.ENROLLMENT_COUNT_DESC), 1, 3, 2);
            assertSelection(mapper, filteredByUniversity(null), 1, 3, 2);

            // Without structured locations the old city text still applies. A sort-only join must
            // keep the row whose university is inactive (its recommendation rate is treated as null).
            assertSelection(mapper, baseCriteria().cityName("旧城市名")
                    .sort(AdmissionGroupSort.RECOMMENDATION_RATE_ASC).build(), 4, 5);
        }
    }

    @Test
    void subjectCategoryShowsOwnTrackPlusUnifiedGroupsOnly() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            try (Statement statement = session.getConnection().createStatement()) {
                statement.executeUpdate("UPDATE t_admission_group SET subject_type = '历史类' WHERE id = 3");
                statement.executeUpdate("UPDATE t_admission_group SET subject_type = '不分文理' WHERE id = 2");
            }
            AdmissionGroupMapper mapper = session.getMapper(AdmissionGroupMapper.class);

            // 未过滤时为 1, 3, 2；物理类考生看不到历史类的 3，不分文理的 2 两类都可见
            assertSelection(mapper, filteredByUniversityBuilder(null)
                    .subjectCategories(List.of("物理类", "不分文理")).build(), 1, 2);
            assertSelection(mapper, filteredByUniversityBuilder(null)
                    .subjectCategories(List.of("历史类", "不分文理")).build(), 3, 2);
            assertSelection(mapper, filteredByUniversityBuilder(null)
                    .subjectCategories(List.of("不分文理")).build(), 2);
        }
    }

    @Test
    void catalogSelectionOrdersByEnrollmentPlansWithoutChangingWholeGroupTotals() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            seedMajors(session.getConnection());
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);

            // Two matching rows in group 1 do not duplicate the group. A group may match via literal ID or unique name.
            assertSelection(groups, catalogCriteria(null), 1, 3, 11, 5, 2);
            assertSelection(groups, catalogCriteria(AdmissionGroupSort.ENROLLMENT_COUNT_ASC), 5, 11, 3, 1, 2);
            assertSelection(groups, catalogCriteria(AdmissionGroupSort.ENROLLMENT_COUNT_DESC), 1, 3, 11, 5, 2);
            assertMajorSelection(majors, catalogCriteria(null), 3011, 1011, 11011, 1012, 5011, 2011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.ENROLLMENT_COUNT_ASC),
                    1012, 5011, 1011, 11011, 3011, 2011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.ENROLLMENT_COUNT_DESC),
                    3011, 1011, 11011, 1012, 5011, 2011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.SAFETY_DESC),
                    1011, 1012, 2011, 3011, 5011, 11011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.RECOMMENDATION_RATE_ASC),
                    2011, 1011, 1012, 11011, 3011, 5011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.RECOMMENDATION_RATE_DESC),
                    1011, 1012, 11011, 2011, 3011, 5011);

            // Group 1 retains its total, including the 2^31-1 places from the nonmatching major 1013.
            var groupCounts = List.of(tuple(1, 2_147_483_667L, 40), tuple(3, 30L, 30), tuple(11, 20L, 100),
                    tuple(5, 0L, 13), tuple(2, null, null));
            assertThat(groups.selectPageByCondition(catalogCriteria(null), 10, 0))
                    .extracting(AdmissionGroup::getId, AdmissionGroup::getEnrollmentCount, AdmissionGroup::getAdmissionCount)
                    .containsExactlyElementsOf(groupCounts);
            assertThat(groups.selectPageByCondition(baseCriteria().build(), 10, 0))
                    .filteredOn(group -> List.of(1, 3, 11, 5, 2).contains(group.getId()))
                    .extracting(AdmissionGroup::getId, AdmissionGroup::getEnrollmentCount, AdmissionGroup::getAdmissionCount)
                    .containsExactlyElementsOf(groupCounts);

            // Plan count follows each row's source year, and remains independent of the actual admission count.
            var majorCounts = List.of(tuple(3011, 3, (short) 2025, "本科批", 30, null),
                    tuple(1011, 1, (short) 2025, "本科批", 20, 10), tuple(11011, 11, (short) 2024, "本科批", 20, 10),
                    tuple(1012, 1, (short) 2025, "本科批", 0, 3), tuple(5011, 5, (short) 2025, "本科批", 0, 5),
                    tuple(2011, 2, (short) 2025, "本科一批", null, 20));
            for (List<AdmissionMajorSearchCandidate> rows : List.of(majors.selectCandidatesByCondition(catalogCriteria(null)),
                    majors.selectPageByCondition(catalogCriteria(null), 10, 0))) {
                assertThat(rows).extracting(AdmissionMajorSearchCandidate::getId, AdmissionMajorSearchCandidate::getGroupId,
                                AdmissionMajorSearchCandidate::getSourceYear, AdmissionMajorSearchCandidate::getBatch,
                                AdmissionMajorSearchCandidate::getEnrollmentCount, AdmissionMajorSearchCandidate::getAdmissionCount)
                        .containsExactlyElementsOf(majorCounts);
            }

            // The inactive university remains without a university filter, but cannot satisfy a catalog tag.
            assertMajorSelection(majors, baseCriteria().tags(List.of("985")).cityName("旧城市名")
                    .catalogMajorIds(List.of(101L)).build());
            // Without selection, an effective raw-code-only row is returned rather than requiring catalog resolution.
            assertMajorSelection(majors, baseCriteria().cityName("旧城市名").build(), 4011, 5011);
        }
    }

    @Test
    void alwaysEnforcesValidSubjectRulesAcrossGroupAndMajorQueries() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            seedMajors(session.getConnection());
            try (Statement statement = session.getConnection().createStatement()) {
                statement.executeUpdate("""
                        INSERT INTO t_admission_group (id, city_name, subjects, requirement_type) VALUES
                            (21, '选科测试', NULL, '不限'),
                            (22, '选科测试', '{}', NULL),
                            (23, '选科测试', '{物理}', ' '),
                            (24, '选科测试', '{物理}', '未知'),
                            (25, '选科测试', '{理科}', NULL),
                            (26, '选科测试', '{文科}', '不限'),
                            (27, '选科测试', '{物理}', '必选1'),
                            (28, '选科测试', '{物理,化学}', '必选2'),
                            (29, '选科测试', '{物理,化学,生物}', '必选3'),
                            (30, '选科测试', '{物理,地理}', '2选1'),
                            (31, '选科测试', '{地理,历史,生物}', '3选1'),
                            (32, '选科测试', NULL, '必选1'),
                            (33, '选科测试', '{物理}', '必选2'),
                            (34, '选科测试', '{物理,物理}', '必选2'),
                            (35, '选科测试', '{物理,未知}', '2选1'),
                            (36, '选科测试', '{化学,历史}', '必选2'),
                            (37, '选科测试', '{生物,地理}', '3选1'),
                            (38, '选科测试', '{理科}', '必选3'),
                            (39, '选科测试', '{物理,NULL}', '2选1'),
                            (40, '选科测试', '{}', '不限'),
                            (41, '选科测试', '{理科}', '必选1'),
                            (42, '选科测试', '{}', '必选1'),
                            (43, '选科测试', '{物理,物理}', '2选1'),
                            (44, '选科测试', '{物理,""}', '2选1'),
                            (45, '选科测试', '{理科}', '未知'),
                            (46, '选科测试', '{技术}', '必选1'),
                            (47, '选科测试', '{物理,技术}', '必选2')
                        """);
                statement.executeUpdate("""
                        INSERT INTO t_admission_major_score (id, group_id)
                        SELECT id, id FROM t_admission_group WHERE city_name = '选科测试'
                        """);
            }
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);
            AdmissionGroupCriteria automatic = subjectCriteria().build();
            assertSelection(groups, automatic, 21, 25, 27, 28, 29, 30, 31, 40, 41);
            assertMajorSelection(majors, automatic, 21, 25, 27, 28, 29, 30, 31, 40, 41);

            AdmissionGroupCriteria unrestricted = subjectCriteria().unrestrictedSubjectsOnly(true).build();
            assertSelection(groups, unrestricted, 21, 25, 40, 41);
            assertMajorSelection(majors, unrestricted, 21, 25, 40, 41);

            AdmissionGroupCriteria required = subjectCriteria().requiredSubjects(List.of("物理", "化学")).build();
            assertSelection(groups, required, 28, 29);
            assertMajorSelection(majors, required, 28, 29);
            AdmissionGroupCriteria singleRequired = subjectCriteria().requiredSubjects(List.of("物理")).build();
            assertSelection(groups, singleRequired, 27, 28, 29);
            assertMajorSelection(majors, singleRequired, 27, 28, 29);

            // 浙江科目池含「技术」：选科要求里出现「技术」时能正常参与匹配；其他省份科目池没有技术则不匹配。
            String zhejiangPool = "{物理,化学,生物,政治,历史,地理,技术}";
            AdmissionGroupCriteria withoutTechnology = subjectCriteria().userSubjects("{化学,生物,技术}").build();
            assertSelection(groups, withoutTechnology, 21, 31, 40);
            AdmissionGroupCriteria withTechnology = subjectCriteria()
                    .userSubjects("{化学,生物,技术}").groupSubjects(zhejiangPool).build();
            assertSelection(groups, withTechnology, 21, 31, 40, 46);
            assertMajorSelection(majors, withTechnology, 21, 31, 40, 46);
            AdmissionGroupCriteria requiredTechnology = subjectCriteria()
                    .userSubjects("{化学,生物,技术}").groupSubjects(zhejiangPool)
                    .requiredSubjects(List.of("技术")).build();
            assertSelection(groups, requiredTechnology, 46);
        }
    }

    @Test
    void tuitionBoundsAreInclusiveAndDistinguishZeroFromUnknownTuition() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            seedMajors(session.getConnection());
            try (Statement statement = session.getConnection().createStatement()) {
                statement.executeUpdate("""
                        INSERT INTO t_admission_group (id, city_name)
                        SELECT id, '学费测试' FROM generate_series(21, 27) AS data(id)
                        """);
                statement.executeUpdate("""
                        INSERT INTO t_admission_major_score (id, group_id, tuition, is_deleted) VALUES
                            (2101, 21, 0, FALSE),
                            (2201, 22, NULL, FALSE),
                            (2301, 23, 1000, FALSE),
                            (2401, 24, 2000, FALSE),
                            (2501, 25, 2001, FALSE),
                            (2601, 26, 1500, TRUE)
                        """);
            }
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);
            AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder criteria = baseCriteria().cityName("学费测试");

            AdmissionGroupCriteria unfiltered = criteria.build();
            assertSelection(groups, unfiltered, 21, 22, 23, 24, 25, 26, 27);
            assertMajorSelection(majors, unfiltered, 2101, 2201, 2301, 2401, 2501);

            AdmissionGroupCriteria freeOnly = criteria.maxTuition(0).build();
            assertSelection(groups, freeOnly, 21);
            assertMajorSelection(majors, freeOnly, 2101);

            AdmissionGroupCriteria anyKnownTuition = criteria.maxTuition(null).minTuition(0).build();
            assertSelection(groups, anyKnownTuition, 21, 23, 24, 25);
            assertMajorSelection(majors, anyKnownTuition, 2101, 2301, 2401, 2501);

            AdmissionGroupCriteria withinRange = criteria.minTuition(1000).maxTuition(2000).build();
            assertSelection(groups, withinRange, 23, 24);
            assertMajorSelection(majors, withinRange, 2301, 2401);

            AdmissionGroupCriteria exact = criteria.minTuition(2000).build();
            assertSelection(groups, exact, 24);
            assertMajorSelection(majors, exact, 2401);
        }
    }

    @Test
    void catalogConstraintAndTuitionFiltersMustMatchTheSameActiveMajorDetail() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            seedMajors(session.getConnection());
            try (Statement statement = session.getConnection().createStatement()) {
                statement.executeUpdate("""
                        INSERT INTO t_admission_group (id, city_name)
                        SELECT id, '标签测试' FROM generate_series(21, 28) AS data(id)
                        """);
                statement.executeUpdate("""
                        INSERT INTO t_admission_major_score
                            (id, group_id, major_id, constraints, extra_major_names, tuition, is_deleted)
                        VALUES
                            (2101, 21, 101, '{限制丙}', NULL, 1500, FALSE),
                            (2102, 21, 105, '{限制甲}', NULL, 1500, FALSE),
                            (2201, 22, 105, '{限制乙}', '{唯一专业}', 1000, FALSE),
                            (2301, 23, 101, NULL, NULL, 1500, FALSE),
                            (2401, 24, 101, '{限制甲,限制丙}', NULL, 1500, FALSE),
                            (2501, 25, 101, '{限制甲}', NULL, 1500, TRUE),
                            (2502, 25, 105, '{限制甲}', NULL, 1500, FALSE),
                            (2601, 26, 101, '{}', NULL, 1500, FALSE),
                            (2701, 27, 101, '{限制丙}', NULL, 2000, FALSE),
                            (2702, 27, 101, '{限制甲}', NULL, 2001, FALSE)
                        """);
            }
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);
            AdmissionGroupCriteria include = baseCriteria().cityName("标签测试")
                    .includeConstraintNames(List.of("限制甲", "限制乙")).build();
            assertSelection(groups, include, 21, 22, 24, 25, 27);
            assertMajorSelection(majors, include, 2102, 2201, 2401, 2502, 2702);

            AdmissionGroupCriteria excludeWithCatalog = baseCriteria().cityName("标签测试").catalogMajorIds(List.of(101L))
                    .excludeConstraintNames(List.of("限制丙", "未匹配")).build();
            assertSelection(groups, excludeWithCatalog, 22, 23, 26, 27);
            assertMajorSelection(majors, excludeWithCatalog, 2201, 2301, 2601, 2702);

            AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder combined = baseCriteria().cityName("标签测试")
                    .catalogMajorIds(List.of(101L)).includeConstraintNames(List.of("限制甲", "限制乙"))
                    .excludeConstraintNames(List.of("限制丙"));
            AdmissionGroupCriteria withoutTuition = combined.build();
            assertSelection(groups, withoutTuition, 22, 27);
            assertMajorSelection(majors, withoutTuition, 2201, 2702);

            // Group 27 has a row satisfying the tuition bound and another satisfying the catalog and constraints.
            AdmissionGroupCriteria withTuition = combined.minTuition(1000).maxTuition(2000).build();
            assertSelection(groups, withTuition, 22);
            assertMajorSelection(majors, withTuition, 2201);
        }
    }

    @Test
    void evaluationGradesFilterUniversitiesInTheConfiguredRoundWithoutDuplicatingResults() throws SQLException {
        try (FixtureSession fixture = openSession()) {
            SqlSession session = fixture.session();
            seed(session.getConnection());
            seedMajors(session.getConnection());
            try (Statement statement = session.getConnection().createStatement()) {
                statement.execute("""
                        CREATE TEMP TABLE t_subject_evaluation (
                            university_id BIGINT, discipline_code VARCHAR(20), evaluation_round VARCHAR(20),
                            evaluation_grade VARCHAR(5), status SMALLINT
                        )
                        """);
                statement.executeUpdate("INSERT INTO t_universities (id, status) VALUES (7, 1)");
                statement.executeUpdate("""
                        INSERT INTO t_subject_evaluation VALUES
                            (1, '0101', '第四轮', 'A+', 1), (1, '0201', '第四轮', 'A+', 1),
                            (1, '0301', '第四轮', 'B-', 1), (2, '0101', '第四轮', 'B-', 1),
                            (3, '0101', '第四轮', 'A', 1),
                            (4, '0101', '第三轮', 'A+', 1), (4, '0201', '第三轮', 'C+', 1),
                            (5, '0101', '第四轮', 'A+', 1), (5, '0201', '第四轮', 'C', 1),
                            (6, '0101', '第四轮', 'A+', 0), (6, '0201', '第四轮', 'C-', 0),
                            (7, '0101', '第四轮', 'B+', 1), (99, '0101', '第四轮', 'A-', 1)
                        """);
            }
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);
            SubjectEvaluationMapper evaluations = session.getMapper(SubjectEvaluationMapper.class);
            var criteria = baseCriteria().evaluationRound("第四轮").sort(AdmissionGroupSort.SAFETY_ASC);

            // University 1 qualifies by multiple evaluations, so both groups (and all their majors) appear once.
            AdmissionGroupCriteria multiGrade = criteria.evaluationGrades(List.of("A+", "B-")).build();
            assertSelection(groups, multiGrade, 1, 2, 11);
            assertMajorSelection(majors, multiGrade, 1011, 1012, 1013, 1014, 2011, 11011);

            AdmissionGroupCriteria exactGrade = criteria.evaluationGrades(List.of("A")).build();
            assertSelection(groups, exactGrade, 3);
            assertMajorSelection(majors, exactGrade, 3011);

            // University 5 is inactive and still visible with no grade screening.
            AdmissionGroupCriteria noGrades = criteria.evaluationGrades(List.of()).cityName("旧城市名").build();
            assertSelection(groups, noGrades, 4, 5);
            assertMajorSelection(majors, noGrades, 4011, 5011);

            // B+ comes from university 7, which has no admission groups at all.
            assertThat(evaluations.selectAdmissionGrades("第四轮")).containsExactlyInAnyOrder("A+", "A", "B+", "B-");
            assertThat(evaluations.selectAdmissionGrades("第三轮")).containsExactlyInAnyOrder("A+", "C+");
            assertThat(evaluations.selectAdmissionGrades("第五轮")).isEmpty();
        }
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder subjectCriteria() {
        return baseCriteria().cityName("选科测试").userSubjects("{物理,化学,生物,理科}");
    }

    private static FixtureSession openSession() {
        UnpooledDataSource dataSource = new UnpooledDataSource("org.postgresql.Driver", System.getenv(TEST_URL),
                "postgres", null);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("admission-test", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(AdmissionGroupMapper.class);
        configuration.addMapper(AdmissionMajorSearchMapper.class);
        configuration.addMapper(SubjectEvaluationMapper.class);
        return new FixtureSession(new MybatisSqlSessionFactoryBuilder().build(configuration).openSession());
    }

    private record FixtureSession(SqlSession session) implements AutoCloseable {
        @Override
        public void close() {
            try {
                // JDBC fixture statements do not mark the MyBatis session dirty.
                session.rollback(true);
            } finally {
                session.close();
            }
        }
    }

    private static void assertMajorSelection(AdmissionMajorSearchMapper mapper, AdmissionGroupCriteria criteria, Integer... ids) {
        assertThat(mapper.countByCondition(criteria)).isEqualTo(ids.length);
        assertThat(mapper.selectCandidatesByCondition(criteria)).extracting(AdmissionMajorSearchCandidate::getId).containsExactly(ids);
        for (int offset = 0; offset <= ids.length; offset += 2) {
            assertThat(mapper.selectPageByCondition(criteria, 2, offset)).extracting(AdmissionMajorSearchCandidate::getId)
                    .containsExactlyElementsOf(List.of(ids).subList(offset, Math.min(offset + 2, ids.length)));
        }
    }

    private static AdmissionGroupCriteria catalogCriteria(AdmissionGroupSort sort) {
        return baseCriteria().catalogMajorIds(List.of(101L, 102L, 104L)).sort(sort).build();
    }

    private static void assertSelection(AdmissionGroupMapper mapper, AdmissionGroupCriteria criteria, Integer... ids) {
        assertThat(mapper.countByCondition(criteria)).isEqualTo(ids.length);
        assertThat(mapper.selectCandidatesByCondition(criteria)).extracting(AdmissionGroup::getId).containsExactly(ids);
        for (int offset = 0; offset <= ids.length; offset += 2) {
            assertThat(mapper.selectPageByCondition(criteria, 2, offset)).extracting(AdmissionGroup::getId)
                    .containsExactlyElementsOf(List.of(ids).subList(offset, Math.min(offset + 2, ids.length)));
        }
    }

    private static AdmissionGroupCriteria filteredByUniversity(AdmissionGroupSort sort) {
        return filteredByUniversityBuilder(sort).build();
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder filteredByUniversityBuilder(AdmissionGroupSort sort) {
        return baseCriteria().sort(sort).cityName("旧城市名")
                .locations(List.of(new AdmissionGroupCriteria.Location("浙江", List.of("杭州", "宁波")),
                        new AdmissionGroupCriteria.Location("上海", List.of())))
                .tags(List.of("985", "211")).famousUnion(List.of("C9", "E9"))
                .nature(List.of("公办")).educationLevel(List.of("本科"))
                .category(List.of("综合")).department(List.of("教育部"));
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder baseCriteria() {
        return AdmissionGroupCriteria.builder().province("广西").batchAliases("{本科批,本科一批}")
                .startYear((short) 2023).endYear((short) 2025).userSubjects("{物理,化学,生物}")
                .groupSubjects("{物理,化学,生物,政治,历史,地理}");
    }

    private static void installEnrollmentCountFunction(Statement statement) throws SQLException {
        Path migration = Files.isRegularFile(ENROLLMENT_MIGRATION)
                ? ENROLLMENT_MIGRATION : Path.of("..").resolve(ENROLLMENT_MIGRATION);
        try {
            var function = ENROLLMENT_FUNCTION.matcher(Files.readString(migration));
            if (!function.find()) {
                throw new AssertionError("Enrollment count function not found in " + migration);
            }
            // PostgreSQL resolves temporary tables implicitly but never looks in pg_temp for unqualified functions.
            String schema = "admission_mapper_" + UUID.randomUUID().toString().replace("-", "");
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET LOCAL search_path TO " + schema);
            statement.execute(function.group());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load " + migration, e);
        }
    }

    private static void seedMajors(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            installEnrollmentCountFunction(statement);
            statement.execute("""
                    CREATE TEMP TABLE t_major (
                        id BIGINT PRIMARY KEY, major_name VARCHAR(100), major_code VARCHAR(20), status SMALLINT
                    )
                    """);
            statement.execute("""
                    CREATE TEMP TABLE t_admission_major_score (
                        id INTEGER PRIMARY KEY, group_id INTEGER, major_id BIGINT,
                        major_code VARCHAR(20), major_name VARCHAR(100), history JSONB,
                        constraints TEXT[], extra_major_names TEXT[], tuition INTEGER, is_deleted BOOLEAN DEFAULT FALSE
                    )
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_major VALUES
                        (101, '唯一专业', '0801', 1), (102, '重名专业', '0802', 1), (103, '重名专业', '0803', 0),
                        (104, '下架专业', '0804', 0), (105, '其他专业', '0805', 1)
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_admission_group (id, university_id, year, admission_count, enrollment_count)
                    VALUES (11, 1, 2024, 100, 20)
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_admission_major_score (id, group_id, major_id, major_code, major_name, history, is_deleted) VALUES
                        (1011, 1, 101, 'A1', '曾用名称', '[{"year":2024,"admissionCount":99,"enrollmentCount":99},
                            {"year":2025,"admissionCount":10,"enrollmentCount":20},
                            {"year":2025,"admissionCount":1000,"enrollmentCount":1000}]', DEFAULT),
                        (1012, 1, NULL, 'A2', '唯一专业', '[{"year":"2025","admissionCount":"3","enrollmentCount":0}]', DEFAULT),
                        (1013, 1, 105, 'A3', '唯一专业', '[{"year":2025,"enrollmentCount":2147483647}]', DEFAULT),
                        (1014, 1, NULL, 'A4', '重名专业', '[{"year":2025,"enrollmentCount":0}]', DEFAULT),
                        (2011, 2, 102, 'B1', '使用目录 ID', '[{"year":2024,"enrollmentCount":22},{"year":2025,"admissionCount":20}]', DEFAULT),
                        (3011, 3, 101, 'C1', '唯一专业', '[{"year":2024,"admissionCount":100,"enrollmentCount":100},
                            {"year":2025,"admissionCount":"未知","enrollmentCount":30}]', DEFAULT),
                        (4011, 4, NULL, '0801', '只有招生代码相同', '[{"year":2025,"admissionCount":100,"enrollmentCount":100}]', DEFAULT),
                        (5011, 5, NULL, 'E1', '唯一专业', '[{"year":2025,"admissionCount":5,"enrollmentCount":0}]', DEFAULT),
                        (6011, 6, 104, 'F1', '唯一专业', NULL, DEFAULT),
                        (6012, 6, NULL, 'F2', '下架专业', NULL, DEFAULT),
                        (6013, 6, 999, 'F3', '唯一专业', NULL, DEFAULT),
                        (6014, 6, 101, 'F4', '唯一专业', NULL, TRUE),
                        (6015, 6, NULL, '0802', '重名专业', NULL, DEFAULT),
                        (6016, 6, NULL, 'F6', '唯一专业方向', NULL, DEFAULT),
                        (7011, 7, 101, 'G1', '唯一专业', NULL, DEFAULT),
                        (8011, 8, 101, 'H1', '唯一专业', NULL, DEFAULT),
                        (9011, 9, 101, 'I1', '唯一专业', NULL, DEFAULT),
                        (10011, 10, 101, 'J1', '唯一专业', NULL, DEFAULT),
                        (11011, 11, 101, 'K1', '唯一专业', '[{"year":2025,"admissionCount":1000,"enrollmentCount":1000},
                            {"year":2024,"admissionCount":10,"enrollmentCount":20}]', DEFAULT)
                    """);
        }
    }

    private static void seed(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET LOCAL search_path TO pg_temp");
            statement.execute("""
                    CREATE TEMP TABLE t_universities (
                        id BIGINT PRIMARY KEY, province_name VARCHAR(50), city_name VARCHAR(50),
                        status SMALLINT, tags TEXT[], famous_union TEXT[], nature VARCHAR(50),
                        education_level VARCHAR(50), category VARCHAR(50), department VARCHAR(100),
                        recommendation_rate NUMERIC(5,2)
                    )
                    """);
            statement.execute("""
                    CREATE TEMP TABLE t_admission_group (
                        id INTEGER PRIMARY KEY, university_id BIGINT, province VARCHAR(20) DEFAULT '广西',
                        city_name VARCHAR(50) DEFAULT '旧数据', batch VARCHAR(50) DEFAULT '本科批',
                        subject_type VARCHAR(20) DEFAULT '物理类',
                        year SMALLINT DEFAULT 2025, admission_count INTEGER, enrollment_count BIGINT, min_rank INTEGER,
                        subjects TEXT[] DEFAULT '{}', requirement_type VARCHAR(10) DEFAULT '不限',
                        history JSONB, is_deleted BOOLEAN DEFAULT FALSE
                    )
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_universities VALUES
                        (1, '浙江', '杭州', 1, '{985}', '{C9}', '公办', '本科', '综合', '教育部', 25),
                        (2, '浙江', '宁波', 1, '{211}', '{E9}', '公办', '本科', '综合', '教育部', 10),
                        (3, '上海', '上海', 1, '{985}', '{C9}', '公办', '本科', '综合', '教育部', NULL),
                        (4, '浙江', '温州', 1, '{985}', '{C9}', '公办', '本科', '综合', '教育部', 5),
                        (5, '浙江', '杭州', 0, '{985}', '{C9}', '公办', '本科', '综合', '教育部', 2),
                        (6, '上海', '上海', 1, '{985}', '{其他}', '公办', '本科', '综合', '教育部', 3)
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_admission_group
                        (id, university_id, city_name, admission_count, enrollment_count, subjects, requirement_type,
                         province, batch, is_deleted)
                    VALUES
                        (1, 1, DEFAULT, 40, 2147483667, '{物理,化学}', '必选2', DEFAULT, DEFAULT, DEFAULT),
                        (2, 2, DEFAULT, NULL, NULL, '{地理,化学}', '2选1', DEFAULT, '本科一批', DEFAULT),
                        (3, 3, DEFAULT, 30, 30, '{}', '不限', DEFAULT, DEFAULT, DEFAULT),
                        (4, 4, '旧城市名', 12, 100, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (5, 5, '旧城市名', 13, 0, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (6, 6, DEFAULT, 14, NULL, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (7, 1, DEFAULT, 15, NULL, '{文科}', '不限', DEFAULT, DEFAULT, DEFAULT),
                        (8, 1, DEFAULT, 16, NULL, DEFAULT, DEFAULT, DEFAULT, DEFAULT, TRUE),
                        (9, 1, DEFAULT, 17, NULL, DEFAULT, DEFAULT, '浙江', DEFAULT, DEFAULT),
                        (10, 1, DEFAULT, 18, NULL, DEFAULT, DEFAULT, DEFAULT, '专科批', DEFAULT)
                    """);
        }
    }
}
