package com.haifeng.common.service.algorithm.safety.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class SafetyCalcResult {

    /** 安全系数 0.00~1.00；数据不足时为 null（没有系数，不代表"0 分"） */
    private BigDecimal safetyLevel;

    /** 等级简称：搏/冲/稳/保/垫/禁/缺 */
    private String levelShort;

    /** 说明（约束原因或数据不足提示） */
    private String safetyDescription;

    /** 是否有足够数据支撑该系数；false 表示"数据不足"，调用方不应把它当结论 */
    @Builder.Default
    private boolean dataSufficient = true;

    /** 首年招生（组内无任何历史录取数据）；与"有历史但数据不足"区分，概率同样不可用 */
    @Builder.Default
    private boolean firstYear = false;

    public static SafetyCalcResult blocked(String reason) {
        return SafetyCalcResult.builder()
                .safetyLevel(BigDecimal.ZERO)
                .levelShort("禁")
                .safetyDescription(reason)
                .dataSufficient(true)
                .build();
    }

    /**
     * 数据不足：不返回安全系数，也不返回任何确定性等级。
     * <p>
     * 与 {@link #blocked(String)} 的区别：禁 = 有硬性限制，确定不能报；
     * 数据不足 = 没有证据，不知道能不能报。
     */
    public static SafetyCalcResult insufficient(String reason) {
        return SafetyCalcResult.builder()
                .safetyLevel(null)
                .levelShort("缺")
                .safetyDescription(reason != null ? reason : "历史数据不足，暂无法评估录取概率")
                .dataSufficient(false)
                .build();
    }

    /** 兼容旧调用：无历史数据同样属于"数据不足"，不再返回"禁" */
    public static SafetyCalcResult noData() {
        return insufficient("暂无历史录取数据，无法评估录取概率");
    }

    /** 首年招生：无任何历史，与断档（有数据但异常）严格区分，概率不可用 */
    public static SafetyCalcResult firstYear() {
        return SafetyCalcResult.builder()
                .safetyLevel(null)
                .levelShort("缺")
                .safetyDescription("首年招生，暂无历史录取数据，概率不可用")
                .dataSufficient(false)
                .firstYear(true)
                .build();
    }
}
