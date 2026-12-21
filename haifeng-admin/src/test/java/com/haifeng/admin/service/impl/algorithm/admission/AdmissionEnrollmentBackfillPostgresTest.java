package com.haifeng.admin.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

// Runs against the same opt-in disposable PostgreSQL database as the common mapper tests.
@EnabledIfEnvironmentVariable(named = "HAIFENG_ADMISSION_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/admission_mapper_test")
class AdmissionEnrollmentBackfillPostgresTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void fillsOnlyTheFirstSameYearEntryAndNeverOverwritesZeroOrOtherData() throws Exception {
        try (SqlSession session = openSession(); Statement sql = session.getConnection().createStatement()) {
            sql.execute("""
                    CREATE TEMP TABLE t_admission_major_score (
                        id integer PRIMARY KEY, group_id integer NOT NULL, major_code text NOT NULL,
                        history jsonb NOT NULL, description text, is_deleted boolean NOT NULL,
                        updated_at timestamptz NOT NULL DEFAULT now()
                    ) ON COMMIT DROP
                    """);
            sql.executeUpdate("""
                    INSERT INTO t_admission_major_score (id, group_id, major_code, history, description, is_deleted)
                    VALUES (1, 100, '080901', '[{"year":2024,"enrollmentCount":9},
                             {"year":"0x7e9","enrollmentCount":4},{"year":2025.5},{"year":4294969321},
                             {"year":2025,"admissionCount":7,"minScore":620,"minRank":123,"note":"原值"},
                             {"year":2025,"admissionCount":8}]', '原简介', FALSE),
                           (2, 100, '080902', '[{"year":" 2025 ","enrollmentCount":null}]', NULL, FALSE),
                           (3, 100, '080903', '[{"year":2025}]', NULL, TRUE)
                    """);
            AdmissionMajorScoreMapper mapper = session.getMapper(AdmissionMajorScoreMapper.class);

            assertThat(mapper.fillMissingEnrollmentCount(1, 100, "080901", 2025, 0)).isEqualTo(1);
            assertThat(mapper.fillMissingEnrollmentCount(1, 100, "080901", 2025, 99)).isZero();
            assertThat(mapper.fillMissingEnrollmentCount(1, 100, "080901", 2026, 99)).isZero();
            assertThat(mapper.fillMissingEnrollmentCount(2, 999, "080902", 2025, 12)).isZero();
            assertThat(mapper.fillMissingEnrollmentCount(2, 100, "changed", 2025, 12)).isZero();
            assertThat(mapper.fillMissingEnrollmentCount(2, 100, "080902", 2025, 12)).isEqualTo(1);
            assertThat(mapper.fillMissingEnrollmentCount(3, 100, "080903", 2025, 12)).isZero();

            try (var results = sql.executeQuery("SELECT history, description FROM t_admission_major_score ORDER BY id")) {
                assertThat(results.next()).isTrue();
                assertThat(objectMapper.readTree(results.getString("history"))).isEqualTo(json("""
                        [{"year":2024,"enrollmentCount":9},
                         {"year":"0x7e9","enrollmentCount":4},{"year":2025.5},{"year":4294969321},
                         {"year":2025,"admissionCount":7,"minScore":620,"minRank":123,"note":"原值","enrollmentCount":0},
                         {"year":2025,"admissionCount":8}]
                        """));
                assertThat(results.getString("description")).isEqualTo("原简介");
                assertThat(results.next()).isTrue();
                assertThat(objectMapper.readTree(results.getString("history")))
                        .isEqualTo(json("[{\"year\":\" 2025 \",\"enrollmentCount\":12}]"));
                assertThat(results.next()).isTrue();
                assertThat(objectMapper.readTree(results.getString("history"))).isEqualTo(json("[{\"year\":2025}]"));
            }
        }
    }

    private SqlSession openSession() {
        UnpooledDataSource ds = new UnpooledDataSource("org.postgresql.Driver",
                System.getenv("HAIFENG_ADMISSION_TEST_JDBC_URL")
                        + "?sslmode=disable&gssEncMode=disable&connectTimeout=5&socketTimeout=10",
                "postgres", null);
        var configuration = new MybatisConfiguration(new Environment("test", new JdbcTransactionFactory(), ds));
        configuration.addMapper(AdmissionMajorScoreMapper.class);
        return new MybatisSqlSessionFactoryBuilder().build(configuration).openSession();
    }

    private JsonNode json(String value) throws Exception {
        return objectMapper.readTree(value);
    }
}
