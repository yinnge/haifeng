package com.haifeng.common.service.algorithm.config;

import com.haifeng.common.entity.algorithm.GaokaoConfig;
import com.haifeng.common.mapper.algorithm.GaokaoConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 高考算法全局配置（单行 id=1）的进程内缓存。
 *
 * <p>安全系数计算是"逐专业"粒度的：一个 200 条的列表请求会算上千次系数，
 * 而每次计算都要读这份全局配置。原先是每条专业 {@code selectOne} 一次，
 * 等于把一行静态配置查上千遍，是专业组列表变慢的主因。</p>
 *
 * <p>配置是人工维护的静态数据，这里做短 TTL 缓存（与 {@code BatchLineResolver} /
 * {@code SafetyLevelDictCache} 同一套做法）；admin 保存配置后调用 {@link #evict()}
 * 立即失效，TTL 只作兜底（多实例部署时其他节点的兜底）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GaokaoConfigCache {

    /** 兜底 TTL：配置保存会主动 evict，这里只防"漏改/多实例"场景读到永久旧值 */
    private static final long CACHE_TTL_MILLIS = 60_000L;

    private final GaokaoConfigMapper gaokaoConfigMapper;

    private volatile CacheEntry cache;

    /**
     * 读取全局配置；库中不存在时返回 null（由调用方按"配置缺失"处理）。
     */
    public GaokaoConfig get() {
        CacheEntry current = cache;
        long now = System.currentTimeMillis();
        if (current != null && now - current.loadedAt < CACHE_TTL_MILLIS) {
            return current.config;
        }
        GaokaoConfig config = gaokaoConfigMapper.selectSingleton();
        cache = new CacheEntry(config, now);
        return config;
    }

    /**
     * 清除缓存：admin 修改配置后必须调用，保证算法即时生效。
     */
    public void evict() {
        cache = null;
        log.info("高考算法全局配置缓存已清除");
    }

    private record CacheEntry(GaokaoConfig config, long loadedAt) {
    }
}
