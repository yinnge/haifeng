package com.haifeng.common.service.algorithm.safety;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.common.entity.algorithm.BatchScoreLine;
import com.haifeng.common.mapper.algorithm.BatchScoreLineMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 批次省控线解析器（供安全系数计算使用）。
 *
 * <p>峰期拿不到当年分数线是常态，因此解析策略是「同年优先 + 回退最近年份」，
 * 并把回退距离回传给调用方，用于对"陈旧线"降低权重：</p>
 * <ol>
 *   <li>该 (省份, 科类, 批次, 年份) 有值 → 直接用，距离 0；</li>
 *   <li>缺 → 在 [年份-5, 年份] 内取该批次最近一年，距离 = 年份差；</li>
 *   <li>都缺 → 返回 null，由调用方决定是禁用线差分量还是退回档案里存的线。</li>
 * </ol>
 *
 * <p>年份不对外暴露：回退逻辑与距离只参与权重，不进入任何出参。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BatchLineResolver {

    /** 回退窗口（与 getBatchLines / getRank 的 5 年窗口保持一致） */
    private static final int LOOKBACK_YEARS = 5;
    /** 批次线是人工维护的静态数据，短 TTL 缓存即可，避免逐专业查库 */
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    private final BatchScoreLineMapper batchScoreLineMapper;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * 解析某年某批次的省控线。
     *
     * @param province    省份
     * @param subjectType 科类（物理/历史/理科/文科）
     * @param batch       批次（本科批/提前批/专科批…）
     * @param year        目标年份
     * @return 命中的分数线；全部缺失返回 null
     */
    public ResolvedLine resolve(String province, String subjectType, String batch, int year) {
        if (province == null || subjectType == null || batch == null || batch.isBlank()) {
            return null;
        }
        List<BatchScoreLine> lines = load(province, subjectType, batch);
        if (lines.isEmpty()) {
            return null;
        }
        // 同年优先，其次按距离逐年后退
        for (int back = 0; back <= LOOKBACK_YEARS; back++) {
            int targetYear = year - back;
            for (BatchScoreLine line : lines) {
                if (line.getYear() != null && line.getYear() == targetYear
                        && line.getScoreLine() != null && line.getScoreLine() > 0) {
                    return new ResolvedLine(line.getScoreLine(), targetYear, back);
                }
            }
        }
        return null;
    }

    private List<BatchScoreLine> load(String province, String subjectType, String batch) {
        String key = province + '|' + subjectType + '|' + batch;
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(key);
        if (cached != null && now - cached.loadedAt < CACHE_TTL_MILLIS) {
            return cached.lines;
        }
        List<BatchScoreLine> lines = batchScoreLineMapper.selectList(
                new LambdaQueryWrapper<BatchScoreLine>()
                        .eq(BatchScoreLine::getProvince, province)
                        .eq(BatchScoreLine::getSubjectType, subjectType)
                        .eq(BatchScoreLine::getBatch, batch)
                        .select(BatchScoreLine::getYear, BatchScoreLine::getScoreLine));
        if (lines == null) {
            lines = Collections.emptyList();
        }
        cache.put(key, new CacheEntry(lines, now));
        return lines;
    }

    /**
     * 命中的分数线 + 回退距离。
     *
     * @param scoreLine 分数线
     * @param year      实际命中的年份（仅内部使用，不对外暴露）
     * @param distance  与目标年份的距离（0 = 同年）
     */
    public record ResolvedLine(int scoreLine, int year, int distance) {
    }

    private record CacheEntry(List<BatchScoreLine> lines, long loadedAt) {
    }
}
