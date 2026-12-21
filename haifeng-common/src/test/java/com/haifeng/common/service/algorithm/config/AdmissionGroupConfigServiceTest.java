package com.haifeng.common.service.algorithm.config;

import com.haifeng.common.entity.algorithm.AdmissionGroupConfig;
import com.haifeng.common.mapper.algorithm.AdmissionGroupConfigMapper;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService.Snapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionGroupConfigServiceTest {

    private static final String KEY = "haifeng:admission:group-config:v1";
    private static final Duration TTL = Duration.ofSeconds(60);

    @Mock
    private AdmissionGroupConfigMapper mapper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> values;

    private AdmissionGroupConfigService service;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(values);
        service = new AdmissionGroupConfigService(mapper, redisTemplate);
    }

    @Test
    void cacheHitReturnsBothFieldsWithoutDatabaseReadOrTtlRefresh() {
        when(values.get(KEY)).thenReturn("2027:试点评估:特别轮");

        assertThat(service.get()).isEqualTo(new Snapshot((short) 2027, "试点评估:特别轮"));

        verifyNoInteractions(mapper);
        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    @Test
    void cacheMissAfterHitReadsBothUpdatedFieldsAndWritesOneValueWithSixtySecondTtl() {
        when(values.get(KEY)).thenReturn("2026:第四轮").thenReturn(null);
        when(mapper.selectSingleton()).thenReturn(config((short) 2028, "特别轮:第二次"));

        assertThat(service.get()).isEqualTo(new Snapshot((short) 2026, "第四轮"));
        verifyNoInteractions(mapper);
        assertThat(service.get()).isEqualTo(new Snapshot((short) 2028, "特别轮:第二次"));

        verify(mapper).selectSingleton();
        verify(values, times(2)).get(KEY);
        verify(values).set(KEY, "2028:特别轮:第二次", TTL);
        verifyNoMoreInteractions(values);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2029", "无效年份:第五轮", "1999:第五轮", "2030: \t"})
    void invalidCacheIsReplacedWithDatabaseSnapshot(String invalidValue) {
        when(values.get(KEY)).thenReturn(invalidValue);
        when(mapper.selectSingleton()).thenReturn(config((short) 2029, "第五轮"));

        assertThat(service.get()).isEqualTo(new Snapshot((short) 2029, "第五轮"));

        verify(values).set(KEY, "2029:第五轮", TTL);
    }

    @Test
    void redisReadFailureFallsBackToDatabaseWithoutRetryingRedis() {
        when(values.get(KEY)).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        when(mapper.selectSingleton()).thenReturn(config((short) 2028, "扩展轮次"));

        assertThat(service.get()).isEqualTo(new Snapshot((short) 2028, "扩展轮次"));

        verify(mapper).selectSingleton();
        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    @Test
    void redisWriteFailureDoesNotDiscardDatabaseSnapshot() {
        when(mapper.selectSingleton()).thenReturn(config((short) 2028, "扩展轮次"));
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(values).set(KEY, "2028:扩展轮次", TTL);

        assertThat(service.get()).isEqualTo(new Snapshot((short) 2028, "扩展轮次"));
    }

    @Test
    void missingDatabaseRowFailsClearlyWithoutCachingDefaults() {
        assertThatThrownBy(service::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("缺少", "t_admission_group_config", "id=1");

        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(shorts = {1999, 2101})
    void invalidDatabaseYearFailsWithoutCaching(Short invalidYear) {
        when(mapper.selectSingleton()).thenReturn(config(invalidYear, "第四轮"));

        assertThatThrownBy(service::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("t_admission_group_config", "unified_year");

        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \t　", "一二三四五六七八九十一二三四五六七八九十轮"})
    void invalidDatabaseRoundFailsWithoutCaching(String invalidRound) {
        when(mapper.selectSingleton()).thenReturn(config((short) 2029, invalidRound));

        assertThatThrownBy(service::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("t_admission_group_config", "evaluation_round");

        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    @Test
    void databaseFailurePropagatesWithoutCachingDefaults() {
        var databaseFailure = new DataAccessResourceFailureException("Database unavailable");
        when(mapper.selectSingleton()).thenThrow(databaseFailure);

        assertThatThrownBy(service::get).isSameAs(databaseFailure);

        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    private static AdmissionGroupConfig config(Short year, String round) {
        AdmissionGroupConfig config = new AdmissionGroupConfig();
        config.setId(1L);
        config.setUnifiedYear(year);
        config.setEvaluationRound(round);
        return config;
    }
}
