package com.haifeng.app.service.impl.algorithm.admission;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 安全系数「冷计算」单飞协调器。
 *
 * <p>同一个档案指纹（同一用户/同一份档案）的候选集是固定的：当缓存为空时，
 * 多个标签页、连点档位、或同一出口的多个人同时查询，会各自把整个目录重算一遍，
 * 在小机器上直接把 CPU 打满。这里用 Redis 协调：</p>
 * <ul>
 *   <li>第一个请求拿到锁并计算，算完先写缓存、再打"就绪"标记、最后释放锁；</li>
 *   <li>后来的请求发现锁被占，就等"就绪"标记出现（或锁消失），然后直接读缓存；</li>
 *   <li>等不到（持锁方异常/超时）就自己算，保证不会因为锁而卡住请求。</li>
 * </ul>
 *
 * <p>锁与标记都只是"省算力"，不承担正确性职责：拿不到锁、Redis 异常都不影响结果。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SafetyComputeLock {

    private static final String LOCK_KEY_PREFIX = "haifeng:lock:safety-compute:";
    private static final String READY_KEY_PREFIX = "haifeng:algo:safety-ready:";
    /** 锁 TTL：一次冷计算（单省数千组）远小于该值；异常未释放时最多占用这么久 */
    private static final long LOCK_TTL_SECONDS = 30;
    /** 就绪标记 TTL：与组级系数缓存（10 分钟）对齐 */
    private static final long READY_TTL_MINUTES = 10;
    /** 等别人算完的最长时间：等不到就自己算 */
    private static final long DEFAULT_WAIT_MILLIS = 6000;
    private static final long POLL_MILLIS = 100;

    /** 只释放自己持有的锁，避免误删他人的锁 */
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    /**
     * 尝试获取锁。
     *
     * @return 持有锁时返回 token（用于释放）；被他人持有时返回 {@code null}；
     * Redis 异常时也返回 token（降级为"不互斥"，直接计算，不影响正确性）
     */
    public String tryAcquire(String fingerprint) {
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey(fingerprint), token, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
            return Boolean.TRUE.equals(acquired) ? token : null;
        } catch (Exception e) {
            log.warn("获取安全系数计算锁失败，本次不做单飞控制", e);
            return token;
        }
    }

    /**
     * 标记"该指纹的缓存已写好"，让等待中的请求可以直接读缓存。
     */
    public void markReady(String fingerprint) {
        try {
            redisTemplate.opsForValue()
                    .set(readyKey(fingerprint), "1", READY_TTL_MINUTES, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn("写入安全系数缓存就绪标记失败", e);
        }
    }

    /**
     * 等持锁方把缓存写好：出现就绪标记、或锁已释放（含异常退出）就返回。
     *
     * @param maxWaitMillis 最长等待时间
     */
    public void awaitReadyOrTimeout(String fingerprint, long maxWaitMillis) {
        long budget = maxWaitMillis > 0 ? Math.min(maxWaitMillis, DEFAULT_WAIT_MILLIS) : DEFAULT_WAIT_MILLIS;
        long deadline = System.currentTimeMillis() + budget;
        try {
            while (System.currentTimeMillis() < deadline) {
                if (Boolean.TRUE.equals(redisTemplate.hasKey(readyKey(fingerprint)))) {
                    return;
                }
                // 持锁方已退出（成功时会先打标记，所以这里多半是失败/超时）→ 不再干等
                if (!Boolean.TRUE.equals(redisTemplate.hasKey(lockKey(fingerprint)))) {
                    return;
                }
                Thread.sleep(POLL_MILLIS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("等待安全系数计算完成失败，直接继续", e);
        }
    }

    /**
     * 释放锁；只有 token 匹配才删除。
     */
    public void release(String fingerprint, String token) {
        if (token == null) {
            return;
        }
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(lockKey(fingerprint)), token);
        } catch (Exception e) {
            log.warn("释放安全系数计算锁失败（等待 TTL 自动过期）", e);
        }
    }

    private String lockKey(String fingerprint) {
        return LOCK_KEY_PREFIX + fingerprint;
    }

    private String readyKey(String fingerprint) {
        return READY_KEY_PREFIX + fingerprint;
    }
}
