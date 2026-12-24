package com.haifeng.app.vo.algorithm.pdf;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 用户高考档案上下文（PDF AI 分析用）
 * <p>从 t_member_gaokao 提取，供 AI 提示词与 PDF 封面展示使用。
 * 仅包含 AI 分析及硬条件判断所需的字段，不包含完整档案信息。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberGaokaoContextVO {

    // ========== 必填字段 ==========

    /** 省份 */
    private String province;

    /** 高考文化总分（不含政策性照顾加分） */
    private Integer score;

    /** 政策性照顾加分（默认 0） */
    private Integer policyBonus;

    /** 位次 */
    private Integer rank;

    /** 位次来源（系统查询/用户自定义） */
    private String rankSource;

    /** 选科类型（物理/历史/文科/理科） */
    private String subjectType;

    // ========== 可选：各科成绩 ==========

    /** 语文成绩 */
    private Integer scoreChinese;

    /** 数学成绩 */
    private Integer scoreMath;

    /** 外语成绩（日语等小语种同样存此列） */
    private Integer scoreForeignLanguage;

    /** 物理成绩 */
    private Integer scorePhysics;

    /** 化学成绩 */
    private Integer scoreChemistry;

    /** 生物成绩 */
    private Integer scoreBiology;

    /** 政治成绩 */
    private Integer scorePolitics;

    /** 历史成绩 */
    private Integer scoreHistory;

    /** 地理成绩 */
    private Integer scoreGeography;

    /** 技术成绩（浙江 7 选 3） */
    private Integer scoreTechnology;

    /** 单科成绩是否为标准分（海南：60–300，非原始分，不能按原始分解读） */
    private Boolean scoreStandardized;

    // ========== 可选：身体条件（建议性参考） ==========

    /** 视力类型（裸眼/矫正） */
    private String visionType;

    /** 是否色盲 */
    private Boolean isColorBlind;

    /** 是否色弱 */
    private Boolean isColorWeak;

    /** 能否准确识别红、黄、绿、蓝、紫任一颜色 */
    private Boolean isSingleColorRecognizable;

    /** 左眼视力 */
    private BigDecimal visionLeft;

    /** 右眼视力 */
    private BigDecimal visionRight;

    /** 听力状况 */
    private String hearing;

    /** 传染病 */
    private String infectiousDisease;

    /** 身高（厘米） */
    private Integer heightCm;

    /** 50米跑成绩（秒） */
    private BigDecimal fitness50m;

    /** 立定跳远成绩（厘米） */
    private BigDecimal fitnessLongJump;

    /** 1000米跑成绩（秒） */
    private BigDecimal fitness1000m;

    /** 引体向上次数（次） */
    private Integer fitnessPullup;

    // ========== 可选：身份条件 ==========

    /** 是否应届生 */
    private Boolean isFreshGraduate;

    /** 是否贫困县户籍 */
    private Boolean isPovertyCounty;

    /** 民族代码（GB 3304） */
    private String ethnicity;

    /** 出生日期 */
    private LocalDate birthDate;

    /** 婚姻状况 */
    private String maritalStatus;

    /** 外语口试等级 */
    private String oralExamLevel;

    /** 户籍县行政区划代码 */
    private String householdCountyCode;

    /** 学籍县行政区划代码 */
    private String schoolCountyCode;

    /** 本地实际就读年限 */
    private Integer localStudyYears;

    /** 监护人户籍是否与考生同县 */
    private Boolean guardianHouseholdSame;

    /** 高校专项报名审核状态 */
    private String specialPlanSignupStatus;

    // ========== 可选：批次与线差 ==========

    /** 批次名称 */
    private String batch;

    /** 批次省控线 */
    private Integer batchLineScore;

    /** 线差（含加分总分 - 省控线） */
    private Integer scoreAboveLine;

    // ========== 可选：考生画像与约束条件 ==========

    /** 性别 */
    private String gender;

    /** 其他疾病 */
    private String otherHealthConditions;

    /** 政审情况 */
    private String politicalReviewStatus;

    /** 性格特质 */
    private String personalityTraits;

    /** 是否接受基层岗位 */
    private Boolean acceptGrassroot;

    /** 是否接受倒班 */
    private Boolean acceptShiftWork;

    /** 是否接受夜班 */
    private Boolean acceptNightWork;

    /** 是否接受长期出差 */
    private Boolean acceptBusinessTrip;

    /** 是否接受异地工作 */
    private Boolean acceptRelocation;

    /** 兴趣倾向 */
    private String interestDirection;

    /** 排斥行业/岗位 */
    private String rejectedIndustries;

    /** 学费承受度（元/年） */
    private Integer tuitionAffordability;

    /** 是否留本省 */
    private Boolean stayInProvince;

    /** 家庭资源 */
    private String familyResources;

    /** 发展定位 */
    private String careerDevPath;

    /** 排斥方向 */
    private String rejectedDirections;

    /** 意向专业（AI 推荐核心输入） */
    private String intendedMajor;

    /** 意向城市 */
    private String targetCity;

    /** 四年总预算（元） */
    private Integer budgetTotal;

    /** 是否接受出国 */
    private Boolean acceptAbroad;
}
