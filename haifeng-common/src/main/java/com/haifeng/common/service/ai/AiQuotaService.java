package com.haifeng.common.service.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.haifeng.common.constant.RedisKeyConstant;
import com.haifeng.common.entity.system.SystemSettings;
import com.haifeng.common.entity.user.Member;
import com.haifeng.common.exception.QuotaExceededException;
import com.haifeng.common.mapper.system.SystemSettingsMapper;
import com.haifeng.common.mapper.user.MemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * PDF 生成配额（累计次数制，不再按日重置）：
 * - 发放：付费开通 VIP / 续费成功、管理员授予老师身份时，按 system_settings.api_number 发放对应次数并累加
 * - 消费：每次生成/重新生成成功发起时扣 1 次（t_member.pdf_quota 原子扣减），扣不到抛 QuotaExceededException（HTTP 429）
 * - 回退：生成失败时返还 1 次，不超过累计获赠次数
 * - 上限来源：system_settings.api_number（Redis 缓存 5 分钟，默认 3），后台调整后对新发放生效
 * - 1 次 PDF = 1 额度，内部 N+1 次 AI 调用不另计
 * - 以 DB 为准（付费权益不依赖 Redis 持久化，重启/清缓存不丢失）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiQuotaService {

    private static final long API_NUMBER_CACHE_TTL_MIN = 5L;
    private static final int DEFAULT_API_NUMBER = 3;

    private final RedisTemplate<String, Object> redisTemplate;
    private final SystemSettingsMapper settingsMapper;
    private final MemberMapper memberMapper;

    /**
     * 发放 PDF 导出次数（在付费成功 / 授予老师身份的事务内调用）
     *
     * @return 本次实际发放次数（用户不存在时返回 0）
     */
    public int grant(Long memberId) {
        int amount = Math.max(1, getApiNumberLimit());
        int affected = memberMapper.grantPdfQuota(memberId, amount, OffsetDateTime.now());
        if (affected == 0) {
            log.warn("Grant PDF quota skipped: member not found, memberId={}", memberId);
            return 0;
        }
        log.info("PDF quota granted: memberId={}, amount={}", memberId, amount);
        return amount;
    }

    /**
     * 消费 1 次 PDF 导出次数；剩余不足时抛 QuotaExceededException。
     */
    public void consume(Long memberId) {
        int affected = memberMapper.consumePdfQuota(memberId, OffsetDateTime.now());
        if (affected == 0) {
            log.warn("PDF report quota exceeded: memberId={}", memberId);
            throw new QuotaExceededException();
        }
    }

    /**
     * 配额回退：生成失败分支调用，避免用户损失次数。
     * 仅当剩余 < 累计获赠时返还，防止超额回退。
     */
    public void refund(Long memberId) {
        try {
            int affected = memberMapper.refundPdfQuota(memberId, OffsetDateTime.now());
            log.info("PDF quota refunded: memberId={}, affected={}", memberId, affected);
        } catch (Exception e) {
            log.warn("Failed to refund PDF quota for memberId={}: {}", memberId, e.getMessage());
        }
    }

    /**
     * 撤销订单时回收该订单发放的次数（最多回收当前仍剩余的部分，不产生负数）。
     */
    public void reclaim(Long memberId, int amount) {
        if (amount <= 0) {
            return;
        }
        int affected = memberMapper.reclaimPdfQuota(memberId, amount, OffsetDateTime.now());
        log.info("PDF quota reclaimed: memberId={}, amount={}, affected={}", memberId, amount, affected);
    }

    /**
     * 单次发放上限（来自 system_settings.api_number，Redis 缓存 5 分钟，默认 3）
     */
    public int getApiNumberLimit() {
        Object cached = redisTemplate.opsForValue().get(RedisKeyConstant.API_NUMBER_CACHE_KEY);
        if (cached instanceof Number) {
            return ((Number) cached).intValue();
        }
        List<SystemSettings> rows = settingsMapper.selectList(Wrappers.<SystemSettings>lambdaQuery());
        int limit = DEFAULT_API_NUMBER;
        if (rows != null && !rows.isEmpty() && rows.get(0).getApiNumber() != null) {
            limit = rows.get(0).getApiNumber();
        }
        redisTemplate.opsForValue().set(RedisKeyConstant.API_NUMBER_CACHE_KEY, limit,
                API_NUMBER_CACHE_TTL_MIN, TimeUnit.MINUTES);
        return limit;
    }

    /**
     * 查询当前用户 PDF 生成配额状态
     */
    public QuotaStatus getQuotaStatus(Long memberId) {
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            return new QuotaStatus(0, 0, 0);
        }
        int total = member.getPdfQuotaTotal() != null ? member.getPdfQuotaTotal() : 0;
        int remaining = member.getPdfQuota() != null ? member.getPdfQuota() : 0;
        return new QuotaStatus(total, Math.max(0, total - remaining), remaining);
    }

    /**
     * PDF 配额状态
     * @param totalGranted 累计获赠次数（来自历次付费 / 老师授予时的 api_number）
     * @param used 累计已使用次数
     * @param remaining 当前剩余可用次数
     */
    public record QuotaStatus(int totalGranted, int used, int remaining) {
    }
}
