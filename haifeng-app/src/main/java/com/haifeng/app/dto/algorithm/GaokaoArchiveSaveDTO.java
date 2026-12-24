package com.haifeng.app.dto.algorithm;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 保存高考档案请求 DTO
 * <p>score 为高考文化总分（不含政策性照顾加分），投档总分 = score + policyBonus。</p>
 */
@Data
public class GaokaoArchiveSaveDTO {

    // ========== 必填字段 ==========

    @NotNull(message = "高考年份不能为空")
    @Min(value = 2020, message = "高考年份不能早于2020")
    @Max(value = 2030, message = "高考年份不能晚于2030")
    private Short gaokaoYear;

    @NotBlank(message = "高考省份不能为空")
    @Size(max = 30, message = "高考省份最多30个字符")
    private String gaokaoProvince;

    /** 文化总分：注解只做兜底，按省份满分（海南 900 / 上海 660 / 默认 750）在 service 校验 */
    @NotNull(message = "高考总分不能为空")
    @Min(value = 0, message = "高考总分不能小于0")
    @Max(value = 1000, message = "高考总分不合法")
    private Integer score;

    /** 政策性照顾加分（默认 0；一分一段表与线差按含加分总分口径） */
    @Min(value = 0, message = "政策加分不能小于0")
    @Max(value = 50, message = "政策加分不能大于50")
    private Integer policyBonus;

    @NotNull(message = "位次不能为空")
    @Min(value = 1, message = "位次必须大于0")
    private Integer rank;

    /** 位次来源（系统查询/用户自定义），由调用方显式标记，服务端不自动推断 */
    @Size(max = 20, message = "位次来源最多20个字符")
    private String rankSource;

    @NotBlank(message = "首选科目不能为空")
    @Size(max = 20, message = "首选科目最多20个字符")
    private String subjectType;

    /**
     * 第二科目（3+1+2 再选科目之一 / 3+3 选考科目之一）
     */
    @Size(max = 20, message = "第二科目最多20个字符")
    private String secondSubjectType;

    /**
     * 第三科目（3+1+2 再选科目之一 / 3+3 选考科目之一）
     */
    @Size(max = 20, message = "第三科目最多20个字符")
    private String thirdSubjectType;

    @NotBlank(message = "批次不能为空")
    @Size(max = 50, message = "批次最多50个字符")
    private String batch;

    @NotNull(message = "批次数据年份不能为空")
    @Min(value = 2020, message = "批次数据年份不能早于2020")
    @Max(value = 2030, message = "批次数据年份不能晚于2030")
    private Short batchDataYear;

    @NotNull(message = "批次省控线不能为空")
    @Min(value = 0, message = "批次省控线不能小于0")
    @Max(value = 1000, message = "批次省控线不合法")
    private Integer batchLineScore;

    // ========== 可选字段：各科成绩 ==========
    // 注解只做宽松兜底（海南单科标准分最高 300）；按省份的精确范围在 GaokaoArchiveServiceImpl.validateScores 校验：
    // 普通省份语数外 0-150、选考 0-100；标准分省份（海南）单科 60-300。

    @Min(value = 0, message = "语文成绩不能小于0")
    @Max(value = 300, message = "语文成绩不能大于300")
    private Integer scoreChinese;

    @Min(value = 0, message = "数学成绩不能小于0")
    @Max(value = 300, message = "数学成绩不能大于300")
    private Integer scoreMath;

    /** 外语成绩（日语等小语种同样存此列） */
    @Min(value = 0, message = "外语成绩不能小于0")
    @Max(value = 300, message = "外语成绩不能大于300")
    private Integer scoreForeignLanguage;

    @Min(value = 0, message = "物理分数不能小于0")
    @Max(value = 300, message = "物理分数不能大于300")
    private Integer scorePhysics;

    @Min(value = 0, message = "化学分数不能小于0")
    @Max(value = 300, message = "化学分数不能大于300")
    private Integer scoreChemistry;

    @Min(value = 0, message = "生物分数不能小于0")
    @Max(value = 300, message = "生物分数不能大于300")
    private Integer scoreBiology;

    @Min(value = 0, message = "政治分数不能小于0")
    @Max(value = 300, message = "政治分数不能大于300")
    private Integer scorePolitics;

    @Min(value = 0, message = "历史分数不能小于0")
    @Max(value = 300, message = "历史分数不能大于300")
    private Integer scoreHistory;

    @Min(value = 0, message = "地理分数不能小于0")
    @Max(value = 300, message = "地理分数不能大于300")
    private Integer scoreGeography;

    /** 技术分数（浙江 7 选 3） */
    @Min(value = 0, message = "技术分数不能小于0")
    @Max(value = 300, message = "技术分数不能大于300")
    private Integer scoreTechnology;

    // ========== 可选字段：外语语种 ==========

    @Size(max = 20, message = "外语语种最多20个字符")
    private String foreignLanguage;

    @Size(max = 10, message = "外语口试等级最多10个字符")
    private String oralExamLevel;

    // ========== 可选字段：身体条件 ==========

    @Size(max = 10, message = "视力类型最多10个字符")
    private String visionType;

    private Boolean isColorBlind;
    private Boolean isColorWeak;
    private Boolean isSingleColorRecognizable;

    @DecimalMin(value = "0.0", message = "左眼视力不能小于0")
    @DecimalMax(value = "5.5", message = "左眼视力不能大于5.5")
    private BigDecimal visionLeft;

    @DecimalMin(value = "0.0", message = "右眼视力不能小于0")
    @DecimalMax(value = "5.5", message = "右眼视力不能大于5.5")
    private BigDecimal visionRight;

    private Boolean hasSmellDisorder;

    @Size(max = 20, message = "听力状况最多20个字符")
    private String hearing;

    @Size(max = 20, message = "传染病最多20个字符")
    private String infectiousDisease;

    @Min(value = 100, message = "身高不能小于100厘米")
    @Max(value = 250, message = "身高不能大于250厘米")
    private Integer heightCm;

    @DecimalMin(value = "20.0", message = "体重不能小于20公斤")
    @DecimalMax(value = "200.0", message = "体重不能大于200公斤")
    private BigDecimal weightKg;

    private Boolean isLeftHanded;
    private Boolean hasTattoo;
    private Boolean hasScar;
    private Boolean hasStutter;

    /** 50米跑成绩（秒） */
    @DecimalMin(value = "0.0", message = "50米跑成绩不能小于0")
    @DecimalMax(value = "60.0", message = "50米跑成绩不合法")
    private BigDecimal fitness50m;

    /** 立定跳远成绩（厘米） */
    @DecimalMin(value = "0.0", message = "立定跳远成绩不能小于0")
    @DecimalMax(value = "400.0", message = "立定跳远成绩不合法")
    private BigDecimal fitnessLongJump;

    /** 1000米跑成绩（秒） */
    @DecimalMin(value = "0.0", message = "1000米跑成绩不能小于0")
    @DecimalMax(value = "600.0", message = "1000米跑成绩不合法")
    private BigDecimal fitness1000m;

    /** 引体向上次数（次） */
    @Min(value = 0, message = "引体向上次数不能小于0")
    @Max(value = 100, message = "引体向上次数不合法")
    private Integer fitnessPullup;

    // ========== 可选字段：身份条件 ==========

    private Boolean isFreshGraduate;

    /** 民族代码（GB 3304 两位数字） */
    @Size(max = 10, message = "民族代码最多10个字符")
    private String ethnicity;

    private LocalDate birthDate;

    @Size(max = 10, message = "婚姻状况最多10个字符")
    private String maritalStatus;

    @Size(max = 20, message = "政治面貌最多20个字符")
    private String politicalStatus;

    @Size(max = 20, message = "户籍类型最多20个字符")
    private String householdType;

    private Boolean isPovertyCounty;

    /** 户籍县行政区划代码（GB/T 2260 六位） */
    @Pattern(regexp = "^[0-9]{6}$", message = "户籍县代码须为6位数字")
    private String householdCountyCode;

    /** 学籍县行政区划代码（GB/T 2260 六位） */
    @Pattern(regexp = "^[0-9]{6}$", message = "学籍县代码须为6位数字")
    private String schoolCountyCode;

    /** 本地实际就读年限 */
    @Min(value = 0, message = "本地就读年限不能小于0")
    @Max(value = 12, message = "本地就读年限不能大于12")
    private Integer localStudyYears;

    private Boolean guardianHouseholdSame;

    @Size(max = 20, message = "专项报名状态最多20个字符")
    private String specialPlanSignupStatus;

    // ========== 可选字段：考生画像与约束条件 ==========

    @Size(max = 10, message = "性别最多10个字符")
    private String gender;

    @Size(max = 500, message = "其他疾病最多500个字符")
    private String otherHealthConditions;

    @Size(max = 20, message = "政审情况最多20个字符")
    private String politicalReviewStatus;

    @Size(max = 500, message = "性格特质最多500个字符")
    private String personalityTraits;

    private Boolean acceptGrassroot;
    private Boolean acceptShiftWork;
    private Boolean acceptNightWork;
    private Boolean acceptBusinessTrip;
    private Boolean acceptRelocation;

    @Size(max = 500, message = "兴趣倾向最多500个字符")
    private String interestDirection;

    @Size(max = 500, message = "排斥行业/岗位最多500个字符")
    private String rejectedIndustries;

    /** 学费承受度（元/年） */
    @Min(value = 0, message = "学费承受度不能小于0")
    @Max(value = 500000, message = "学费承受度不能大于500000元/年")
    private Integer tuitionAffordability;

    private Boolean stayInProvince;

    @Size(max = 500, message = "家庭资源最多500个字符")
    private String familyResources;

    @Size(max = 50, message = "发展定位最多50个字符")
    private String careerDevPath;

    @Size(max = 500, message = "排斥方向最多500个字符")
    private String rejectedDirection;

    /** 意向专业（AI 推荐核心输入） */
    @Size(max = 200, message = "意向专业最多200个字符")
    private String intendedMajor;

    /** 意向城市 */
    @Size(max = 100, message = "意向城市最多100个字符")
    private String targetCity;

    /** 四年总预算（元） */
    @Min(value = 0, message = "四年总预算不能小于0")
    @Max(value = 2000000, message = "四年总预算不能大于2000000元")
    private Integer budgetTotal;

    /** 是否接受出国 */
    private Boolean acceptAbroad;
}
