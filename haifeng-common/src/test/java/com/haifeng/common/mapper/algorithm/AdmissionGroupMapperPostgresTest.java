package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.enums.AdmissionGroupSort;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorSearchCandidate;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Run against a disposable local Postgres with POSTGRES_DB=admission_mapper_test and trust auth.
// All DDL and fixtures are temporary and confined to the test session's pg_temp schema.
@EnabledIfEnvironmentVariable(named = AdmissionGroupMapperPostgresTest.TEST_URL,
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/admission_mapper_test")
class AdmissionGroupMapperPostgresTest {
    static final String TEST_URL = "HAIFENG_ADMISSION_TEST_JDBC_URL";

    @Test
    void appliesFiltersAndSortsTheSameRowsForCountCandidatesAndEachPage() throws SQLException {
        try (SqlSession session = openSession()) {
            seed(session.getConnection());
            AdmissionGroupMapper mapper = session.getMapper(AdmissionGroupMapper.class);

            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.RECOMMENDATION_RATE_ASC), 2, 1, 3);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.RECOMMENDATION_RATE_DESC), 1, 2, 3);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.ADMISSION_COUNT_ASC), 3, 1, 2);
            assertSelection(mapper, filteredByUniversity(AdmissionGroupSort.ADMISSION_COUNT_DESC), 1, 3, 2);
            assertSelection(mapper, filteredByUniversity(null), 1, 3, 2);

            // Without structured locations the old city text still applies. A sort-only join must
            // keep the row whose university is inactive (its recommendation rate is treated as null).
            assertSelection(mapper, baseCriteria().cityName("旧城市名")
                    .sort(AdmissionGroupSort.RECOMMENDATION_RATE_ASC).build(), 4, 5);
        }
    }

    @Test
    void appliesCatalogOrAtTheRightLevelAndOrdersMajorRowsByTheirOwnSourceYearCount() throws SQLException {
        try (SqlSession session = openSession()) {
            seed(session.getConnection());
            seedMajors(session.getConnection());
            AdmissionGroupMapper groups = session.getMapper(AdmissionGroupMapper.class);
            AdmissionMajorSearchMapper majors = session.getMapper(AdmissionMajorSearchMapper.class);

            // Two matching rows in group 1 do not duplicate the group. A group may match via literal ID or unique name.
            assertSelection(groups, catalogCriteria(null), 11, 1, 3, 5, 2);
            assertMajorSelection(majors, catalogCriteria(null), 2011, 1011, 11011, 5011, 1012, 3011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.ADMISSION_COUNT_ASC),
                    1012, 5011, 1011, 11011, 2011, 3011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.ADMISSION_COUNT_DESC),
                    2011, 1011, 11011, 5011, 1012, 3011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.SAFETY_DESC),
                    1011, 1012, 2011, 3011, 5011, 11011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.RECOMMENDATION_RATE_ASC),
                    2011, 1011, 1012, 11011, 3011, 5011);
            assertMajorSelection(majors, catalogCriteria(AdmissionGroupSort.RECOMMENDATION_RATE_DESC),
                    1011, 1012, 11011, 2011, 3011, 5011);

            assertThat(majors.selectCandidatesByCondition(catalogCriteria(null)))
                    .extracting(AdmissionMajorSearchCandidate::getId, AdmissionMajorSearchCandidate::getGroupId,
                            AdmissionMajorSearchCandidate::getSourceYear, AdmissionMajorSearchCandidate::getBatch,
                            AdmissionMajorSearchCandidate::getAdmissionCount)
                    .containsExactly(tuple(2011, 2, (short) 2025, "本科一批", 20), tuple(1011, 1, (short) 2025, "本科批", 10),
                            tuple(11011, 11, (short) 2024, "本科批", 10), tuple(5011, 5, (short) 2025, "本科批", 5),
                            tuple(1012, 1, (short) 2025, "本科批", 3), tuple(3011, 3, (short) 2025, "本科批", null));

            // The inactive university remains without a university filter, but cannot satisfy a catalog tag.
            assertMajorSelection(majors, baseCriteria().tags(List.of("985")).cityName("旧城市名")
                    .catalogMajorIds(List.of(101L)).build());
            // Without selection, an effective raw-code-only row is returned rather than requiring catalog resolution.
            assertMajorSelection(majors, baseCriteria().cityName("旧城市名").build(), 4011, 5011);
        }
    }

    private static SqlSession openSession() {
        UnpooledDataSource dataSource = new UnpooledDataSource("org.postgresql.Driver", System.getenv(TEST_URL),
                "postgres", null);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("admission-test", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(AdmissionGroupMapper.class);
        configuration.addMapper(AdmissionMajorSearchMapper.class);
        return new MybatisSqlSessionFactoryBuilder().build(configuration).openSession();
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
        return baseCriteria().catalogMajorIds(List.of(101L, 102L, 104L)).sort(sort)
                .subjectFilter(true).userSubjects("{物理,化学,生物}").build();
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
        return baseCriteria().sort(sort).cityName("旧城市名")
                .locations(List.of(new AdmissionGroupCriteria.Location("浙江", List.of("杭州", "宁波")),
                        new AdmissionGroupCriteria.Location("上海", List.of())))
                .tags(List.of("985", "211")).famousUnion(List.of("C9", "E9"))
                .nature(List.of("公办")).educationLevel(List.of("本科"))
                .category(List.of("综合")).department(List.of("教育部"))
                .subjectFilter(true).userSubjects("{物理,化学,生物}").build();
    }

    private static AdmissionGroupCriteria.AdmissionGroupCriteriaBuilder baseCriteria() {
        return AdmissionGroupCriteria.builder().province("广西").batchAliases("{本科批,本科一批}")
                .startYear((short) 2023).endYear((short) 2025);
    }

    private static void seedMajors(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TEMP TABLE t_major (
                        id BIGINT PRIMARY KEY, major_name VARCHAR(100), major_code VARCHAR(20), status SMALLINT
                    )
                    """);
            statement.execute("""
                    CREATE TEMP TABLE t_admission_major_score (
                        id INTEGER PRIMARY KEY, group_id INTEGER, major_id BIGINT,
                        major_code VARCHAR(20), major_name VARCHAR(100), history JSONB,
                        is_deleted BOOLEAN DEFAULT FALSE
                    )
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_major VALUES
                        (101, '唯一专业', '0801', 1), (102, '重名专业', '0802', 1), (103, '重名专业', '0803', 0),
                        (104, '下架专业', '0804', 0), (105, '其他专业', '0805', 1)
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_admission_group (id, university_id, year, admission_count) VALUES (11, 1, 2024, 100)
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_admission_major_score (id, group_id, major_id, major_code, major_name, history, is_deleted) VALUES
                        (1011, 1, 101, 'A1', '曾用名称', '[{"year":2024,"admissionCount":99},{"year":2025,"admissionCount":10},{"year":2025,"admissionCount":1000}]', DEFAULT),
                        (1012, 1, NULL, 'A2', '唯一专业', '[{"year":"2025","admissionCount":"3"}]', DEFAULT),
                        (1013, 1, 105, 'A3', '唯一专业', NULL, DEFAULT),
                        (1014, 1, NULL, 'A4', '重名专业', NULL, DEFAULT),
                        (2011, 2, 102, 'B1', '使用目录 ID', '[{"year":2025,"admissionCount":20}]', DEFAULT),
                        (3011, 3, 101, 'C1', '唯一专业', '[{"year":2024,"admissionCount":100},{"year":2025,"admissionCount":"未知"}]', DEFAULT),
                        (4011, 4, NULL, '0801', '只有招生代码相同', '[{"year":2025,"admissionCount":100}]', DEFAULT),
                        (5011, 5, NULL, 'E1', '唯一专业', '[{"year":2025,"admissionCount":5}]', DEFAULT),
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
                        (11011, 11, 101, 'K1', '唯一专业', '[{"year":2025,"admissionCount":1000},{"year":2024,"admissionCount":10}]', DEFAULT)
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
                        year SMALLINT DEFAULT 2025, admission_count INTEGER, min_rank INTEGER,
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
                        (id, university_id, city_name, admission_count, subjects, requirement_type, province, batch, is_deleted)
                    VALUES
                        (1, 1, DEFAULT, 40, '{物理,化学}', '必选2', DEFAULT, DEFAULT, DEFAULT),
                        (2, 2, DEFAULT, NULL, '{地理,化学}', '2选1', DEFAULT, '本科一批', DEFAULT),
                        (3, 3, DEFAULT, 30, '{}', '不限', DEFAULT, DEFAULT, DEFAULT),
                        (4, 4, '旧城市名', 12, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (5, 5, '旧城市名', 13, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (6, 6, DEFAULT, 14, DEFAULT, DEFAULT, DEFAULT, DEFAULT, DEFAULT),
                        (7, 1, DEFAULT, 15, '{文科}', '不限', DEFAULT, DEFAULT, DEFAULT),
                        (8, 1, DEFAULT, 16, DEFAULT, DEFAULT, DEFAULT, DEFAULT, TRUE),
                        (9, 1, DEFAULT, 17, DEFAULT, DEFAULT, '浙江', DEFAULT, DEFAULT),
                        (10, 1, DEFAULT, 18, DEFAULT, DEFAULT, DEFAULT, '专科批', DEFAULT)
                    """);
        }
    }
}
