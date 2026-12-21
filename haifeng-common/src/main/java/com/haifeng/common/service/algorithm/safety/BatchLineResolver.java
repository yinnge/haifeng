package com.haifeng.common.service.algorithm.safety;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.common.entity.algorithm.GaokaoBatch;
import com.haifeng.common.entity.algorithm.ScoreLine;
import com.haifeng.common.mapper.algorithm.GaokaoBatchMapper;
import com.haifeng.common.mapper.algorithm.ScoreLineMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 批次省控线解析器（供安全系数计算使用）。
 *
 * <p>批次字典（t_batch）记录每个批次使用的资格线类型，分数线（t_score_line）按
 * 省份/年份/科类/线类型维护具体分数。解析策略仍是「同年优先 + 回退最近年份」，
 * 并把回退距离回传给调用方，用于对"陈旧线"降低权重：</p>
 * <ol>
 *   <li>该 (省份, 科类, 批次, 年份) 能匹配到批次字典和分数线 → 直接用，距离 0；</li>
 *   <li>缺 → 在 [年份-5, 年份] 内取最近一年，距离 = 年份差；</li>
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

    private final GaokaoBatchMapper gaokaoBatchMapper;
    private final ScoreLineMapper scoreLineMapper;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * 解析某年某批次的省控线。
     *
     * @param province    省份
     * @param subjectType 科类（物理类/历史类/理科/文科/不分文理，见 SubjectCategoryUtil）
     * @param batch       批次（批次名称或批次编码）
     * @param year        目标年份
     * @return 命中的分数线；全部缺失返回 null
     */
    public ResolvedLine resolve(String province, String subjectType, String batch, int year) {
        if (province == null || subjectType == null || batch == null || batch.isBlank()) {
            return null;
        }
        List<ResolvedEntry> entries = load(province, subjectType, batch);
        if (entries.isEmpty()) {
            return null;
        }
        // 同年优先，其次按距离逐年后退
        for (int back = 0; back <= LOOKBACK_YEARS; back++) {
            int targetYear = year - back;
            for (ResolvedEntry entry : entries) {
                if (entry.year() == targetYear && entry.scoreLine() > 0) {
                    return new ResolvedLine(entry.scoreLine(), targetYear, back);
                }
            }
        }
        return null;
    }

    private List<ResolvedEntry> load(String province, String subjectType, String batch) {
        String key = province + '|' + subjectType + '|' + batch;
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(key);
        if (cached != null && now - cached.loadedAt < CACHE_TTL_MILLIS) {
            return cached.entries();
        }
        List<ResolvedEntry> entries = new ArrayList<>();
        try {
            List<GaokaoBatch> batches = gaokaoBatchMapper.selectList(
                    new LambdaQueryWrapper<GaokaoBatch>()
                            .eq(GaokaoBatch::getProvince, province)
                            .and(w -> w.eq(GaokaoBatch::getBatchName, batch)
                                    .or().eq(GaokaoBatch::getBatchCode, batch))
                            .select(GaokaoBatch::getYear, GaokaoBatch::getEligibilityLineType));
            if (batches != null && !batches.isEmpty()) {
                Set<String> lineTypes = batches.stream()
                        .map(GaokaoBatch::getEligibilityLineType)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                if (!lineTypes.isEmpty()) {
                    List<ScoreLine> scoreLines = scoreLineMapper.selectList(
                            new LambdaQueryWrapper<ScoreLine>()
                                    .eq(ScoreLine::getProvince, province)
                                    .eq(ScoreLine::getSubjectType, subjectType)
                                    .in(ScoreLine::getLineType, lineTypes)
                                    .select(ScoreLine::getYear, ScoreLine::getLineType, ScoreLine::getScore));
                    if (scoreLines != null) {
                        for (GaokaoBatch b : batches) {
                            if (b.getYear() == null || b.getEligibilityLineType() == null) {
                                continue;
                            }
                            for (ScoreLine line : scoreLines) {
                                if (line.getYear() != null
                                        && line.getYear().shortValue() == b.getYear().shortValue()
                                        && b.getEligibilityLineType().equals(line.getLineType())
                                        && line.getScore() != null && line.getScore() > 0) {
                                    entries.add(new ResolvedEntry(b.getYear(), line.getScore()));
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析批次分数线失败，退回未命中: province={}, subjectType={}, batch={}",
                    province, subjectType, batch, e);
            entries = Collections.emptyList();
        }
        cache.put(key, new CacheEntry(entries, now));
        return entries;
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

    private record ResolvedEntry(short year, int scoreLine) {
    }

    private record CacheEntry(List<ResolvedEntry> entries, long loadedAt) {
    }
}
