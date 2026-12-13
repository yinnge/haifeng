package com.haifeng.admin.vo.algorithm.config;

import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
public class GaokaoConfigDetailVO {
    private BigDecimal defaultDensityK;
    private BigDecimal defaultLineSteepness;
    private BigDecimal defaultRankSteepness;
    private BigDecimal newGaokaoLineWeight;
    private BigDecimal newGaokaoRankWeight;
    private BigDecimal oldGaokaoLineWeight;
    private BigDecimal oldGaokaoRankWeight;
    private BigDecimal weightSoftGroup;
    private BigDecimal weightSoftBoth;
    private List<BigDecimal> yearWeights;

    /** 中位位次缺失时的估算系数 */
    private BigDecimal avgRankFallbackFactor;
    /** 证据覆盖率下限，低于该值判为"数据不足" */
    private BigDecimal minEvidenceCoverage;
    /** 数据质量修正的完整度下限系数 */
    private BigDecimal completenessFloor;
    /** 数据质量收缩幅度上限（向 0.5 拉的最大比例） */
    private BigDecimal qualityPullCap;
    /** 批次线陈旧衰减系数 */
    private BigDecimal lineStalenessDecay;
    /** 批次线陈旧衰减下限 */
    private BigDecimal lineStalenessFloor;

    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer version;
}
