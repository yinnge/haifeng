package com.haifeng.admin.dto.algorithm.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class GaokaoConfigUpdateDTO {

    @NotNull(message = "默认同分密度惩罚系数不能为空")
    @DecimalMin(value = "0.000", message = "默认同分密度惩罚系数不能小于0")
    @DecimalMax(value = "1.000", message = "默认同分密度惩罚系数不能大于1")
    private BigDecimal defaultDensityK;

    @NotNull(message = "默认线差Sigmoid陡度不能为空")
    @DecimalMin(value = "0.00", message = "默认线差Sigmoid陡度不能小于0")
    @DecimalMax(value = "10.00", message = "默认线差Sigmoid陡度不能大于10")
    private BigDecimal defaultLineSteepness;

    @NotNull(message = "默认位次Sigmoid陡度不能为空")
    @DecimalMin(value = "0.00", message = "默认位次Sigmoid陡度不能小于0")
    @DecimalMax(value = "10.00", message = "默认位次Sigmoid陡度不能大于10")
    private BigDecimal defaultRankSteepness;

    @NotNull(message = "新高考线差权重不能为空")
    @DecimalMin(value = "0.00", message = "新高考线差权重不能小于0")
    @DecimalMax(value = "1.00", message = "新高考线差权重不能大于1")
    private BigDecimal newGaokaoLineWeight;

    @NotNull(message = "新高考位次权重不能为空")
    @DecimalMin(value = "0.00", message = "新高考位次权重不能小于0")
    @DecimalMax(value = "1.00", message = "新高考位次权重不能大于1")
    private BigDecimal newGaokaoRankWeight;

    @NotNull(message = "旧高考线差权重不能为空")
    @DecimalMin(value = "0.00", message = "旧高考线差权重不能小于0")
    @DecimalMax(value = "1.00", message = "旧高考线差权重不能大于1")
    private BigDecimal oldGaokaoLineWeight;

    @NotNull(message = "旧高考位次权重不能为空")
    @DecimalMin(value = "0.00", message = "旧高考位次权重不能小于0")
    @DecimalMax(value = "1.00", message = "旧高考位次权重不能大于1")
    private BigDecimal oldGaokaoRankWeight;

    @NotNull(message = "专业组软约束折扣不能为空")
    @DecimalMin(value = "0.0", message = "专业组软约束折扣不能小于0")
    @DecimalMax(value = "1.0", message = "专业组软约束折扣不能大于1")
    private BigDecimal weightSoftGroup;

    @NotNull(message = "专业组+专业软约束折扣不能为空")
    @DecimalMin(value = "0.0", message = "专业组+专业软约束折扣不能小于0")
    @DecimalMax(value = "1.0", message = "专业组+专业软约束折扣不能大于1")
    private BigDecimal weightSoftBoth;

    @NotNull(message = "年份衰减权重不能为空")
    @Size(min = 3, max = 5, message = "年份衰减权重数组长度须为3~5")
    private List<BigDecimal> yearWeights;

    /** 中位位次兜底系数：可选，未传时保留原值（兼容老版后台表单） */
    @DecimalMin(value = "0.500", message = "中位位次兜底系数不能小于0.5")
    @DecimalMax(value = "1.000", message = "中位位次兜底系数不能大于1")
    private BigDecimal avgRankFallbackFactor;

    /** 证据覆盖率下限：可选，未传时保留原值 */
    @DecimalMin(value = "0.00", message = "证据覆盖率下限不能小于0")
    @DecimalMax(value = "1.00", message = "证据覆盖率下限不能大于1")
    private BigDecimal minEvidenceCoverage;

    /** 数据完整度下限系数：可选，未传时保留原值 */
    @DecimalMin(value = "0.00", message = "数据完整度下限系数不能小于0")
    @DecimalMax(value = "1.00", message = "数据完整度下限系数不能大于1")
    private BigDecimal completenessFloor;

    /** 数据质量收缩幅度上限：可选，未传时保留原值 */
    @DecimalMin(value = "0.00", message = "数据质量收缩幅度上限不能小于0")
    @DecimalMax(value = "0.90", message = "数据质量收缩幅度上限不能大于0.9")
    private BigDecimal qualityPullCap;

    /** 批次线陈旧衰减系数：可选，未传时保留原值 */
    @DecimalMin(value = "0.10", message = "批次线陈旧衰减系数不能小于0.1")
    @DecimalMax(value = "1.00", message = "批次线陈旧衰减系数不能大于1")
    private BigDecimal lineStalenessDecay;

    /** 批次线陈旧衰减下限：可选，未传时保留原值 */
    @DecimalMin(value = "0.00", message = "批次线陈旧衰减下限不能小于0")
    @DecimalMax(value = "1.00", message = "批次线陈旧衰减下限不能大于1")
    private BigDecimal lineStalenessFloor;
}
