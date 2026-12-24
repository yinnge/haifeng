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

    /** 目录来源年份的实际录取人数，不是本年计划招生人数。 */
    private Integer admissionCount;

    /** 目录来源年份全组的计划招生人数；任一有效明细缺数据时为 null。 */
    private Long enrollmentCount;

    /** 早于考生高考年份的目录仅供历史参考。 */
    private Boolean historicalReference;
    private Boolean masked;

    /** 安全系数 0.00~1.00 */
    private BigDecimal safetyLevel;

    /** 等级简称：搏/冲/稳/保/垫/禁/缺（缺=历史数据不足，此时 safetyLevel 为 null） */
    private String levelShort;

    /** 说明（约束原因、数据不足或首年招生提示） */
    private String safetyDescription;

    /** 首年招生（组内无任何历史录取数据）；为 true 时 safetyLevel 为 null，概率不可用 */
    private Boolean firstYear;

    private String universityName;

    /** 院校图片 URL（按 universityId 联表补齐，可能为 null，前端需占位图兜底）。 */
    private String universityImageUrl;

    // ===== 以下为按 universityId 从院校主表补齐的院校属性，供前端按院校条件筛选专业组 =====
    /** 省份（DB 裸值，如 北京 / 广西） */
    private String provinceName;
    /** 院校类别（单值，如 综合/理工） */
    private String category;
    /** 院校性质（公办/民办/中外合作） */
    private String nature;
    /** 院校层次，如本科、专科 */
    private String educationLevel;
    /** 推免率（百分比） */
    private BigDecimal recommendationRate;
    private Boolean hasDoctorate;
    private Boolean hasMaster;
    /** 隶属部门 */
    private String department;
    private List<String> tags;
    /** 知名联盟数组（可多值） */
    private List<String> famousUnion;

    private String cityName;
    private String enrollmentCode;
    /** 科类：物理类/历史类/文科/理科/不分文理 */
    private String subjectType;
    private String groupCode;
    private String groupName;
    /** 招生类型（字典中文值；普通值由前端决定是否隐藏） */
    private String planType;
    private List<String> subjects;
    private String requirementType;
    private String description;
    private Integer majorCount;
    private Integer categoryCount;

    private Boolean subjectMatch;
    private String subjectMatchReason;

    private List<YearScoreVO> historyScores;
}
