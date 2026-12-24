package com.haifeng.app.vo.algorithm.admission;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class AdmissionMajorPageVO {
    private Integer id;

    /** 安全系数 0.00~1.00 */
    private BigDecimal safetyLevel;

    /** 等级简称：搏/冲/稳/保/垫/禁/缺（缺=历史数据不足，此时 safetyLevel 为 null） */
    private String levelShort;

    /** 说明（约束原因、数据不足或首年招生提示） */
    private String safetyDescription;

    /** 首年招生（无任何历史录取数据）；为 true 时 safetyLevel 为 null，概率不可用 */
    private Boolean firstYear;

    private String majorCode;
    private String majorName;

    /**
     * 招生大类/试验班包含的真实专业名（标准名）。为空=1级（majorName 本身即标准专业）；
     * 非空=2级，前端点明细时据此弹窗选一个跳详情。
     */
    private List<String> extraMajorNames;

    private String educationLevel;
    private String duration;
    /** 年学费（元/年），null 表示未知。 */
    private Integer tuition;
    private String description;
    private List<String> constraints;

    /** 选科科目数组（V98）：明细级精确选科要求。 */
    private List<String> subjects;
    /** 选科要求类型（V98）：不限/2选1/3选1/必选1/必选2/必选3。 */
    private String requirementType;

    private List<YearScoreVO> historyScores;
}
