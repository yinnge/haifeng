package com.haifeng.common.service.algorithm.config;

import com.haifeng.common.entity.algorithm.AdmissionGroupConfig;
import com.haifeng.common.mapper.algorithm.AdmissionGroupConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/** App 和 Admin 共用的专业组业务配置快照。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdmissionGroupConfigService {

    private static final String CACHE_KEY = "haifeng:admission:group-config:v1";
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final AdmissionGroupConfigMapper mapper;
    private final StringRedisTemplate redisTemplate;

    public Snapshot get() {
        String cached;
        try {
            cached = redisTemplate.opsForValue().get(CACHE_KEY);
        } catch (RuntimeException e) {
            log.warn("读取专业组配置缓存失败，本次直接查库", e);
            return loadFromDatabase();
        }
        if (cached != null) {
            try {
                return decode(cached);
            } catch (IllegalArgumentException e) {
                log.warn("专业组配置缓存内容无效，本次查库并尝试刷新缓存");
            }
        }

        Snapshot snapshot = loadFromDatabase();
        try {
            // 只以第一个冒号分隔，评估轮次原值可以包含冒号。
            redisTemplate.opsForValue().set(CACHE_KEY, snapshot.unifiedYear() + ":" + snapshot.evaluationRound(), CACHE_TTL);
        } catch (RuntimeException e) {
            log.warn("写入专业组配置缓存失败，仍使用数据库结果", e);
        }
        return snapshot;
    }

    private Snapshot loadFromDatabase() {
        AdmissionGroupConfig config = mapper.selectSingleton();
        if (config == null) {
            throw new IllegalStateException("缺少专业组配置 t_admission_group_config (id=1)");
        }
        try {
            if (config.getUnifiedYear() == null) {
                throw new IllegalArgumentException("unified_year 不能为空");
            }
            return new Snapshot(config.getUnifiedYear(), config.getEvaluationRound());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("专业组配置 t_admission_group_config (id=1) 无效：" + e.getMessage(), e);
        }
    }

    private static Snapshot decode(String cached) {
        int separator = cached.indexOf(':');
        if (separator < 0) {
            throw new IllegalArgumentException("缓存缺少字段分隔符");
        }
        return new Snapshot(Short.parseShort(cached.substring(0, separator)), cached.substring(separator + 1));
    }

    public record Snapshot(short unifiedYear, String evaluationRound) {
        public Snapshot {
            if (unifiedYear < 2000 || unifiedYear > 2100) {
                throw new IllegalArgumentException("unified_year 必须在 2000 至 2100 之间");
            }
            if (evaluationRound == null || evaluationRound.isBlank()
                    || evaluationRound.codePointCount(0, evaluationRound.length()) > 20) {
                throw new IllegalArgumentException("evaluation_round 不能为空白且不得超过 20 个字符");
            }
        }
    }
}
