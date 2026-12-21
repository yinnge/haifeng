package com.haifeng.app.vo.algorithm.admission;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class YearScoreVO {
    private Short year;
    private Integer minScore;
    private Integer minRank;
    private BigDecimal avgScore;
    private Integer avgRank;
    private Integer maxScore;
    private Integer maxRank;
    private Integer admissionCount;
    /** 招生人数（计划招生）：与录取人数逐年对比用，旧数据无此 key 时为 null。 */
    private Integer enrollmentCount;
}
