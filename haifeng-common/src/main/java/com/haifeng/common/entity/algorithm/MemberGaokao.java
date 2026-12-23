package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户高考档案实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_member_gaokao")
public class MemberGaokao {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 关联会员ID（唯一）
     */
    private Long memberId;

    // ========== 一、高考基本信息 ==========

    /**
     * 高考年份
     */
    private Short gaokaoYear;

    /**
     * 高考省份
     */
    private String gaokaoProvince;

    /**
     * 高考文化总分（不含政策性照顾加分；投档总分 = score + policyBonus）
     */
    private Integer score;

    /**
     * 政策性照顾加分（默认 0；一分一段表与线差均按含加分总分口径）
     */
    private Integer policyBonus;

    /**
     * 位次（来源由 rankSource 区分）
     */
    private Integer rank;

    /**
     * 位次来源（系统查询/用户自定义）
     */
    private String rankSource;

    // ========== 二、改革模式 ==========

    /**
     * 改革模式（3+3/3+1+2/传统文理）
     */
    private String reformModel;

    // ========== 三、选科信息 ==========

    /**
     * 首选科目/文理类别（第一科目）
     */
    private String subjectType;

    /**
     * 第二科目（3+1+2 再选科目之一 / 3+3 选考科目之一）
     */
    @TableField("second_subject_type")
    private String secondSubjectType;

    /**
     * 第三科目（3+1+2 再选科目之一 / 3+3 选考科目之一）
     */
    @TableField("third_subject_type")
    private String thirdSubjectType;

    /**
     * 全部已选科目（首选 + 再选，自动跳过 null），供选科匹配 / 限报 / 查询过滤统一使用。
     * 命名不使用 get 前缀，避免被 MyBatis-Plus 当作实体属性映射。
     */
    public List<String> resolveAllSubjects() {
        List<String> list = new ArrayList<>();
        if (subjectType != null) list.add(subjectType);
        if (secondSubjectType != null) list.add(secondSubjectType);
        if (thirdSubjectType != null) list.add(thirdSubjectType);
        return list;
    }

    /**
     * 投档总分 = 文化总分 + 政策性照顾加分（缺失按 0 处理）。
     * 命名不使用 get 前缀，避免被 MyBatis-Plus 当作实体属性映射。
     */
    public Integer effectiveTotalScore() {
        if (score == null) {
            return null;
        }
        return score + (policyBonus != null ? policyBonus : 0);
    }

    // ========== 四、各科成绩 ==========

    /**
     * 语文成绩
     */
    private Integer scoreChinese;

    /**
     * 数学成绩
     */
    private Integer scoreMath;

    /**
     * 外语成绩（日语等小语种同样存此列）
     */
    @TableField("score_foreign_language")
    private Integer scoreForeignLanguage;

    /**
     * 物理分数
     */
    @TableField("score_physics")
    private Integer scorePhysics;

    /**
     * 化学分数
     */
    @TableField("score_chemistry")
    private Integer scoreChemistry;

    /**
     * 生物分数
     */
    @TableField("score_biology")
    private Integer scoreBiology;

    /**
     * 政治分数
     */
    @TableField("score_politics")
    private Integer scorePolitics;

    /**
     * 历史分数
     */
    @TableField("score_history")
    private Integer scoreHistory;

    /**
     * 地理分数
     */
    @TableField("score_geography")
    private Integer scoreGeography;

    /**
     * 技术分数（浙江 7 选 3）
     */
    @TableField("score_technology")
    private Integer scoreTechnology;

    // ========== 五、外语语种 ==========

    /**
     * 外语语种
     */
    private String foreignLanguage;

    // ========== 六、身体视觉条件 ==========

    /**
     * 视力类型（裸眼/矫正；军校要求裸眼，临床医学接受矫正）
     */
    private String visionType;

    /**
     * 是否色盲
     */
    private Boolean isColorBlind;

    /**
     * 是否色弱
     */
    private Boolean isColorWeak;

    /**
     * 左眼视力
     */
    private BigDecimal visionLeft;

    /**
     * 右眼视力
     */
    private BigDecimal visionRight;

    /**
     * 是否嗅觉迟钝
     */
    private Boolean hasSmellDisorder;

    /**
     * 能否准确识别红、黄、绿、蓝、紫任一颜色
     */
    private Boolean isSingleColorRecognizable;

    /**
     * 听力状况（正常/听力异常/听力障碍）
     */
    private String hearing;

    /**
     * 传染病（无/乙肝/结核/其他）
     */
    private String infectiousDisease;

    // ========== 七、身体指标 ==========

    /**
     * 身高（厘米）
     */
    private Integer heightCm;

    /**
     * 体重（公斤）
     */
    private BigDecimal weightKg;

    /**
     * 是否左利手
     */
    private Boolean isLeftHanded;

    /**
     * 是否有纹身
     */
    private Boolean hasTattoo;

    /**
     * 是否有面部疤痕
     */
    private Boolean hasScar;

    /**
     * 是否口吃
     */
    private Boolean hasStutter;

    /** 50米跑成绩（秒，公安司法体能测评） */
    @TableField("fitness_50m")
    private BigDecimal fitness50m;

    /** 立定跳远成绩（厘米，公安司法体能测评） */
    @TableField("fitness_long_jump")
    private BigDecimal fitnessLongJump;

    /** 1000米跑成绩（秒，公安司法体能测评） */
    @TableField("fitness_1000m")
    private BigDecimal fitness1000m;

    /** 引体向上次数（次，公安司法体能测评） */
    private Integer fitnessPullup;

    // ========== 八、身份条件 ==========

    /**
     * 是否应届生
     */
    private Boolean isFreshGraduate;

    /**
     * 民族代码（GB 3304 两位数字，如 01 汉族）
     */
    private String ethnicity;

    /**
     * 出生日期（军校限 17–20 岁，公安 16–22 岁）
     */
    private LocalDate birthDate;

    /**
     * 婚姻状况（未婚/已婚，部分军校限未婚）
     */
    private String maritalStatus;

    /**
     * 外语口试等级（优/良/合格/不合格/未考）
     */
    private String oralExamLevel;

    /**
     * 政治面貌（党员/预备党员/团员/群众）
     */
    private String politicalStatus;

    /**
     * 户籍类型（农村户籍/城镇户籍）
     */
    private String householdType;

    /**
     * 是否贫困县户籍
     */
    private Boolean isPovertyCounty;

    /** 户籍县行政区划代码（GB/T 2260 六位） */
    private String householdCountyCode;

    /** 学籍县行政区划代码（GB/T 2260 六位） */
    private String schoolCountyCode;

    /** 本地实际就读年限（专项计划一般要求满3年） */
    private Integer localStudyYears;

    /** 父亲/母亲或法定监护人户籍是否与考生同县 */
    private Boolean guardianHouseholdSame;

    /** 高校专项报名审核状态（未报名/待审核/通过/不通过） */
    private String specialPlanSignupStatus;

    // ========== 九、批次与线差 ==========

    /**
     * 所在批次名称
     */
    private String batch;

    /**
     * 批次数据来源年份
     */
    private Short batchDataYear;

    /**
     * 批次省控线
     */
    private Integer batchLineScore;

    /**
     * 线差（总分-省控线）
     */
    private Integer scoreAboveLine;

    // ========== 十、考生画像与约束条件（PDF报告用） ==========

    /**
     * 性别（男/女）
     */
    private String gender;

    /**
     * 其他疾病（用户自述）
     */
    private String otherHealthConditions;

    /**
     * 政审情况（合格/不合格/未政审）
     */
    private String politicalReviewStatus;

    /**
     * 性格特质
     */
    private String personalityTraits;

    /**
     * 是否接受基层岗位
     */
    private Boolean acceptGrassroot;

    /**
     * 是否接受倒班
     */
    private Boolean acceptShiftWork;

    /**
     * 是否接受夜班
     */
    private Boolean acceptNightWork;

    /**
     * 是否接受长期出差
     */
    private Boolean acceptBusinessTrip;

    /**
     * 是否接受异地工作
     */
    private Boolean acceptRelocation;

    /**
     * 兴趣倾向
     */
    private String interestDirection;

    /**
     * 排斥行业/岗位
     */
    private String rejectedIndustries;

    /**
     * 学费承受度（元/年，每年可承担上限）
     */
    private Integer tuitionAffordability;

    /**
     * 是否必须留本省
     */
    private Boolean stayInProvince;

    /**
     * 家庭资源（体制内亲属、行业资源等）
     */
    private String familyResources;

    /**
     * 发展定位（本科就业/考研深造/并行）
     */
    private String careerDevPath;

    /**
     * 排斥方向
     */
    private String rejectedDirections;

    /** 意向专业（AI 推荐核心输入） */
    private String intendedMajor;

    /** 意向城市 */
    private String targetCity;

    /** 四年总预算（元） */
    private Integer budgetTotal;

    /** 是否接受出国（决定是否推荐中外合作） */
    private Boolean acceptAbroad;

    // ========== 审计字段 ==========

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
