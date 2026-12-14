package com.haifeng.app.vo.algorithm.admission;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class AdmissionGroupPageVO {
    private Integer id;

    /** 专业组目录的来源年份（与考生的高考年份独立）。 */
    private Short sourceYear;

    /** 早于考生高考年份的目录仅供历史参考。 */
    private Boolean historicalReference;
    private Boolean masked;

    /** 安全系数 0.00~1.00 */
    private BigDecimal safetyLevel;

    /** 等级简称：搏/冲/稳/保/垫/禁/缺（缺=历史数据不足，此时 safetyLevel 为 null） */
    private String levelShort;

    /** 说明（约束原因或数据不足提示） */
    private String safetyDescription;

    private String universityName;

    /** 院校图片 URL（按 universityId 联表补齐，可能为 null，前端需占位图兜底）。 */
    private String universityImageUrl;

    private String cityName;
    private String enrollmentCode;
    private String groupCode;
    private String groupName;
    private List<String> subjects;
    private String requirementType;
    private String description;
    private Integer majorCount;
    private Integer categoryCount;

    private Boolean subjectMatch;
    private String subjectMatchReason;

    private List<YearScoreVO> historyScores;
}
