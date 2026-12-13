package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.*;
import com.haifeng.common.config.BigDecimalListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "gaokao_config", autoResultMap = true)
public class GaokaoConfig {

    @TableId(type = IdType.INPUT)
    private Short id;

    private BigDecimal defaultDensityK;
    private BigDecimal defaultLineSteepness;
    private BigDecimal defaultRankSteepness;
    private BigDecimal newGaokaoLineWeight;
    private BigDecimal newGaokaoRankWeight;
    private BigDecimal oldGaokaoLineWeight;
    private BigDecimal oldGaokaoRankWeight;
    private BigDecimal weightSoftGroup;
    private BigDecimal weightSoftBoth;

    /** 中位位次缺失时的估算系数（0.5~1.0），仅在中位位次与最高位次都缺失时生效 */
    private BigDecimal avgRankFallbackFactor;

    /** 证据覆盖率下限（0~1），低于该值返回"数据不足" */
    private BigDecimal minEvidenceCoverage;

    /** 数据质量修正的完整度下限系数（0~1） */
    private BigDecimal completenessFloor;

    /** 数据质量收缩幅度上限（0~1）：把结果拉向 0.5 的最大比例 */
    private BigDecimal qualityPullCap;

    /** 批次线陈旧衰减系数（每远 1 年乘一次） */
    private BigDecimal lineStalenessDecay;

    /** 批次线陈旧衰减下限 */
    private BigDecimal lineStalenessFloor;

    @TableField(typeHandler = BigDecimalListTypeHandler.class)
    private List<BigDecimal> yearWeights;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @Version
    private Integer version;
}
