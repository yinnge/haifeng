package com.haifeng.common.aspect;

import com.haifeng.common.annotation.RateLimit;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.util.IpUtil;
import com.haifeng.common.util.SecurityUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private static final String LIMIT_KEY_PREFIX = "haifeng:limit:api:";

    /**
     * INCR + 首次设置过期时间，原子执行。
     * 原实现先 increment 再 expire，进程在两步之间挂掉会留下永不过期的计数键。
     */
    private static final DefaultRedisScript<Long> INCR_WITH_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) " +
                    "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end " +
                    "return c",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        long maxCount = rateLimit.value();
        long timeWindow = rateLimit.time();

        String subject = resolveSubject();
        String path = getRequestPath();
        String redisKey = LIMIT_KEY_PREFIX + subject + ":" + path;

        Long count = redisTemplate.execute(
                INCR_WITH_EXPIRE_SCRIPT, List.of(redisKey), String.valueOf(timeWindow));

        if (count != null && count > maxCount) {
            // 只在"本窗口第一次被拒"打一条，避免高频刷屏（每个被拒请求都打会瞬间写满日志）
            if (count == maxCount + 1) {
                log.warn("接口请求超限, subject={}, path={}, count={}, limit={}/{}s",
                        subject, path, count, maxCount, timeWindow);
            } else {
                log.debug("接口请求超限(窗口内重复), key={}, count={}", redisKey, count);
            }
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS);
        }

        return joinPoint.proceed();
    }

    /**
     * 限流主体：优先按登录用户（userId），未登录才退回 IP。
     *
     * <p>原来只用 IP，同一出口 IP（公司/校园网、NAT、本地 ::1）下的所有用户共享一个额度，
     * 一个用户的正常操作就能把其他人一起限掉。</p>
     */
    private String resolveSubject() {
        Long userId = SecurityUtil.getCurrentUserId();
        return userId != null ? "u" + userId : "ip" + IpUtil.getClientIp();
    }

    private String getRequestPath() {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                return request.getMethod() + ":" + request.getRequestURI();
            }
        } catch (Exception e) {
            // ignore
        }
        return "unknown";
    }
}
