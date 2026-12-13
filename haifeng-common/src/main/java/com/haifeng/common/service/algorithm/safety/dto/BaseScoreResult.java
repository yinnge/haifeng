package com.haifeng.common.service.algorithm.safety.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 基础分计算结果。
 * <p>
 * 除分值外，还携带"证据覆盖率 / 完整度"，用于区分「用数据算出来的分」和「没数据时凑出来的分」：
 * <ul>
 *   <li>coverage：历史线差 / 位次按年份衰减权重加权后的可用比例（0~1）</li>
 *   <li>completeness：线差与位次<i>同时</i>可用的年份权重占比（0~1），驱动向中性值收缩</li>
 *   <li>insufficient：无任何可用证据，或覆盖率低于配置阈值，此时不应输出具体等级</li>
 * </ul>
 */
@Data
@Builder
public class BaseScoreResult {

    /** 基础分 0.01~0.99 */
    private double score;

    /** 证据覆盖率 0~1 */
    private double coverage;

    /** 完整度 0~1 */
    private double completeness;

    /** 是否判为"数据不足" */
    private boolean insufficient;

    /** 数据不足原因（insufficient=true 时有值） */
    private String reason;

    public static BaseScoreResult insufficient(String reason) {
        return BaseScoreResult.builder()
                .score(0.5)
                .coverage(0)
                .completeness(0)
                .insufficient(true)
                .reason(reason)
                .build();
    }

    public static BaseScoreResult of(double score, double coverage, double completeness) {
        return BaseScoreResult.builder()
                .score(score)
                .coverage(coverage)
                .completeness(completeness)
                .insufficient(false)
                .build();
    }
}
