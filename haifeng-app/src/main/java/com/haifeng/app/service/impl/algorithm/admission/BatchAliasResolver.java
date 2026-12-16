package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 批次匹配解析器：把"用户档案批次 → 目录里可匹配的批次集合"在 Java 侧算好，
 * 让 SQL 只用 {@code batch = ANY(...)}，从而不破坏索引。
 *
 * <p>匹配语义与原 SQL 完全一致（原来写成
 * {@code batch = ? OR batch LIKE ? OR ? LIKE '%'||batch||'%'}）：</p>
 * <ol>
 *   <li>组批次与用户批次完全相同；</li>
 *   <li>组批次包含用户批次（如用户「本科批」，组为「本科批A段」）；</li>
 *   <li>用户批次包含组批次（如用户「本科批A段」，组为「本科批」）。</li>
 * </ol>
 *
 * <p>批次取值只在导入招生计划时变化，这里按省份做 10 分钟 TTL 缓存。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BatchAliasResolver {

    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    private final AdmissionGroupMapper admissionGroupMapper;

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * @param province 招生省份
     * @param batch    用户档案里的批次
     * @return 可命中的批次候选集；至少包含用户批次本身，保证返回值非空
     */
    public List<String> resolve(String province, String batch) {
        if (batch == null || batch.isBlank()) {
            return Collections.singletonList(batch);
        }
        Set<String> matched = new LinkedHashSet<>();
        for (String candidate : distinctBatches(province)) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            if (candidate.equals(batch) || candidate.contains(batch) || batch.contains(candidate)) {
                matched.add(candidate);
            }
        }
        // 字典还没导入该批次（如新批次刚上线）时，退回原值，行为和原来一致
        if (matched.isEmpty()) {
            matched.add(batch);
        }
        return new ArrayList<>(matched);
    }

    private List<String> distinctBatches(String province) {
        if (province == null || province.isBlank()) {
            return Collections.emptyList();
        }
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(province);
        if (cached != null && now - cached.loadedAt < CACHE_TTL_MILLIS) {
            return cached.batches;
        }
        List<String> batches;
        try {
            batches = admissionGroupMapper.selectDistinctBatchesByProvince(province);
        } catch (Exception e) {
            log.warn("查询省份批次字典失败，退回精确匹配: province={}", province, e);
            return Collections.emptyList();
        }
        if (batches == null) {
            batches = Collections.emptyList();
        }
        cache.put(province, new CacheEntry(batches, now));
        return batches;
    }

    private record CacheEntry(List<String> batches, long loadedAt) {
    }
}
