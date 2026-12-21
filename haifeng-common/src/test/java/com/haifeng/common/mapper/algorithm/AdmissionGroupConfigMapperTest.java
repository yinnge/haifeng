package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.haifeng.common.entity.algorithm.AdmissionGroupConfig;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdmissionGroupConfigMapperTest {

    @Test
    void readsAndMapsTheSingletonViaMybatisWithoutConnectingToDatabase() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData databaseMetadata = mock(DatabaseMetaData.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet rows = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(connection.getMetaData()).thenReturn(databaseMetadata);
        when(statement.getConnection()).thenReturn(connection);
        when(statement.execute()).thenReturn(true);
        when(statement.getResultSet()).thenReturn(rows);
        when(rows.getMetaData()).thenReturn(metadata);
        String[] columns = {"id", "unified_year", "evaluation_round", "created_at", "updated_at"};
        int[] types = {Types.BIGINT, Types.SMALLINT, Types.VARCHAR, Types.TIMESTAMP_WITH_TIMEZONE, Types.TIMESTAMP_WITH_TIMEZONE};
        when(metadata.getColumnCount()).thenReturn(columns.length);
        for (int i = 0; i < columns.length; i++) {
            when(metadata.getColumnLabel(i + 1)).thenReturn(columns[i]);
            when(metadata.getColumnType(i + 1)).thenReturn(types[i]);
        }
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-11-01T10:00:00+08:00");
        OffsetDateTime updatedAt = createdAt.plusDays(1);
        when(rows.next()).thenReturn(true, false);
        when(rows.getLong("id")).thenReturn(1L);
        when(rows.getShort("unified_year")).thenReturn((short) 2027);
        when(rows.getString("evaluation_round")).thenReturn("第五轮");
        when(rows.getObject("created_at", OffsetDateTime.class)).thenReturn(createdAt);
        when(rows.getObject("updated_at", OffsetDateTime.class)).thenReturn(updatedAt);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        configuration.setMapUnderscoreToCamelCase(false);
        configuration.addMapper(AdmissionGroupConfigMapper.class);
        try (SqlSession session = new SqlSessionFactoryBuilder().build(configuration).openSession()) {
            AdmissionGroupConfig config = session.getMapper(AdmissionGroupConfigMapper.class).selectSingleton();

            assertThat(config.getId()).isEqualTo(1L);
            assertThat(config.getUnifiedYear()).isEqualTo((short) 2027);
            assertThat(config.getEvaluationRound()).isEqualTo("第五轮");
            assertThat(config.getCreatedAt()).isEqualTo(createdAt);
            assertThat(config.getUpdatedAt()).isEqualTo(updatedAt);
        }
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertThat(sql.getValue().replaceAll("\\s+", " ").trim()).isEqualTo(
                "SELECT id, unified_year, evaluation_round, created_at, updated_at FROM t_admission_group_config WHERE id = 1");
    }
}
