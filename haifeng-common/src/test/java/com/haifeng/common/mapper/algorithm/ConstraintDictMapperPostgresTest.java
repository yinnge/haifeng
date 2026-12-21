package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Test data is confined to the disposable database session's temporary tables.
@EnabledIfEnvironmentVariable(named = ConstraintDictMapperPostgresTest.TEST_URL,
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/admission_mapper_test")
class ConstraintDictMapperPostgresTest {
    static final String TEST_URL = "HAIFENG_ADMISSION_TEST_JDBC_URL";

    @Test
    void admissionOptionsRequireAnExactNameInALiveMajorAndGroup() throws SQLException {
        try (SqlSession session = openSession(); Statement statement = session.getConnection().createStatement()) {
            statement.execute("""
                    CREATE TEMP TABLE t_constraint_dict (
                        code VARCHAR(50) PRIMARY KEY, name VARCHAR(100), category VARCHAR(30), severity VARCHAR(10),
                        sort_order INTEGER, is_active BOOLEAN, is_deleted BOOLEAN
                    )
                    """);
            statement.execute("CREATE TEMP TABLE t_admission_group (id INTEGER PRIMARY KEY, is_deleted BOOLEAN)");
            statement.execute("""
                    CREATE TEMP TABLE t_admission_major_score (
                        group_id INTEGER, constraints TEXT[], is_deleted BOOLEAN
                    )
                    """);
            statement.executeUpdate("""
                    INSERT INTO t_constraint_dict VALUES
                      ('PARTIAL', '身高', '体检', 'HARD', 0, TRUE, FALSE),
                      ('INACTIVE', '停用限制', '体检', 'HARD', 0, FALSE, FALSE),
                      ('DELETED', '删除的字典项', '体检', 'HARD', 0, TRUE, TRUE),
                      ('DELETED_MAJOR', '删除的专业使用', '体检', 'HARD', 0, TRUE, FALSE),
                      ('DELETED_GROUP', '删除的组使用', '体检', 'HARD', 0, TRUE, FALSE),
                      ('UNUSED', '未被使用', '体检', 'HARD', 0, TRUE, FALSE),
                      ('Z_HEIGHT', '身高≥160', '体检', 'HARD', 1, TRUE, FALSE),
                      ('A_LANGUAGE', '外语语种', '语种', 'SOFT', 1, TRUE, FALSE),
                      ('B_OTHER', '其他限制', '其他', 'SOFT', 2, TRUE, FALSE)
                    """);
            statement.executeUpdate("INSERT INTO t_admission_group VALUES (1, FALSE), (2, TRUE), (3, FALSE)");
            statement.executeUpdate("""
                    INSERT INTO t_admission_major_score VALUES
                      (1, ARRAY['身高≥160','外语语种','停用限制','删除的字典项'], FALSE),
                      (1, ARRAY['身高≥160','其他限制'], FALSE),
                      (1, ARRAY['删除的专业使用'], TRUE),
                      (2, ARRAY['删除的组使用'], FALSE),
                      (3, NULL, FALSE), (3, '{}', FALSE)
                    """);
            ConstraintDictMapper mapper = session.getMapper(ConstraintDictMapper.class);

            assertThat(mapper.selectActiveAdmissionOptions())
                    .extracting(ConstraintDict::getCode, ConstraintDict::getName,
                            ConstraintDict::getCategory, ConstraintDict::getSeverity)
                    .containsExactly(tuple("A_LANGUAGE", "外语语种", "语种", "SOFT"),
                            tuple("Z_HEIGHT", "身高≥160", "体检", "HARD"), tuple("B_OTHER", "其他限制", "其他", "SOFT"));
            assertThat(mapper.selectActiveBatchIds(List.of("UNUSED", "INACTIVE", "DELETED")))
                    .extracting(ConstraintDict::getCode).containsExactly("UNUSED");
        }
    }

    private static SqlSession openSession() {
        UnpooledDataSource dataSource = new UnpooledDataSource("org.postgresql.Driver", System.getenv(TEST_URL),
                "postgres", null);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("constraint-test", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(ConstraintDictMapper.class);
        return new MybatisSqlSessionFactoryBuilder().build(configuration).openSession();
    }
}
