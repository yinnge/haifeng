package com.haifeng.app.vo.algorithm;

import com.haifeng.common.enums.ScoreRankLookupStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 位次查询响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScoreRankVO {

    /**
     * 查询用投档总分（文化分 + 政策性照顾加分）
     */
    private Integer totalScore;

    /**
     * 查询三态；非 FOUND 时 rank 为 null，概率不可用
     */
    private ScoreRankLookupStatus lookupStatus;

    /**
     * 非 FOUND 时的提示文案
     */
    private String message;

    /**
     * 位次
     */
    private Integer rank;

    /**
     * 同分人数
     */
    private Integer sameScoreCount;

    /**
     * 数据实际年份（当年无数据时回溯的最近一年；等于查询年份则为 null 或当前年）
     */
    private Integer dataYear;
}
