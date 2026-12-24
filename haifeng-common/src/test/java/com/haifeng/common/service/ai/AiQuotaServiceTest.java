package com.haifeng.common.service.ai;

import com.haifeng.common.entity.system.SystemSettings;
import com.haifeng.common.entity.user.Member;
import com.haifeng.common.exception.QuotaExceededException;
import com.haifeng.common.mapper.system.SystemSettingsMapper;
import com.haifeng.common.mapper.user.MemberMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AiQuotaServiceTest {

    @SuppressWarnings("unchecked")
    private final RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, Object> valueOps = mock(ValueOperations.class);
    private final SystemSettingsMapper settingsMapper = mock(SystemSettingsMapper.class);
    private final MemberMapper memberMapper = mock(MemberMapper.class);

    private AiQuotaService service;

    @BeforeEach
    void setup() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        service = new AiQuotaService(redisTemplate, settingsMapper, memberMapper);
    }

    @Test
    void grant_addsApiNumberAndReturnsAmount() {
        when(valueOps.get("sys:api_number")).thenReturn(5);
        when(memberMapper.grantPdfQuota(eq(42L), eq(5), any())).thenReturn(1);

        assertThat(service.grant(42L)).isEqualTo(5);
        verify(memberMapper).grantPdfQuota(eq(42L), eq(5), any());
    }

    @Test
    void consume_success_whenQuotaAvailable() {
        when(memberMapper.consumePdfQuota(eq(42L), any())).thenReturn(1);

        service.consume(42L);

        verify(memberMapper).consumePdfQuota(eq(42L), any());
    }

    @Test
    void consume_throwsQuotaExceeded_whenNoQuota() {
        when(memberMapper.consumePdfQuota(eq(42L), any())).thenReturn(0);

        assertThatThrownBy(() -> service.consume(42L))
                .isInstanceOf(QuotaExceededException.class);
    }

    @Test
    void refund_callsMapper() {
        when(memberMapper.refundPdfQuota(eq(42L), any())).thenReturn(1);

        service.refund(42L);

        verify(memberMapper).refundPdfQuota(eq(42L), any());
    }

    @Test
    void refund_failure_doesNotPropagateException() {
        when(memberMapper.refundPdfQuota(eq(42L), any())).thenThrow(new RuntimeException("db down"));

        service.refund(42L);
    }

    @Test
    void reclaim_zeroAmount_skipsDb() {
        service.reclaim(42L, 0);

        verifyNoInteractions(memberMapper);
    }

    @Test
    void getQuotaStatus_returnsCumulativeGrantUsedRemaining() {
        when(memberMapper.selectById(42L)).thenReturn(Member.builder()
                .pdfQuotaTotal(10)
                .pdfQuota(7)
                .build());

        AiQuotaService.QuotaStatus status = service.getQuotaStatus(42L);

        assertThat(status.totalGranted()).isEqualTo(10);
        assertThat(status.used()).isEqualTo(3);
        assertThat(status.remaining()).isEqualTo(7);
    }

    @Test
    void apiNumberLimit_cachedInRedis_skipsDb() {
        when(valueOps.get("sys:api_number")).thenReturn(7);

        assertThat(service.getApiNumberLimit()).isEqualTo(7);
        verifyNoInteractions(settingsMapper);
    }

    @Test
    void apiNumberLimit_cacheMiss_loadsFromDbAndCaches() {
        when(valueOps.get("sys:api_number")).thenReturn(null);
        when(settingsMapper.selectList(any())).thenReturn(Arrays.asList(
                SystemSettings.builder().apiNumber(9).build()));

        assertThat(service.getApiNumberLimit()).isEqualTo(9);
        verify(valueOps).set(eq("sys:api_number"), eq(9), eq(5L), java.util.concurrent.TimeUnit.MINUTES);
    }

    @Test
    void apiNumberLimit_dbEmpty_fallbacksToDefault() {
        when(valueOps.get("sys:api_number")).thenReturn(null);
        when(settingsMapper.selectList(any())).thenReturn(Collections.emptyList());

        assertThat(service.getApiNumberLimit()).isEqualTo(3);
    }
}
