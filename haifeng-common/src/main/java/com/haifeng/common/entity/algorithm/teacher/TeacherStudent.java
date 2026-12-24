package com.haifeng.common.entity.algorithm.teacher;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 教师学生实体（学生管理表）
 * <p>
 * 学生「不是真实会员」：无登录、无密码，只归属某位教师（teacher_id → t_member.id），
 * 高考档案字段与 {@code MemberGaokao} 完全一致（镜像），供教师代填志愿时喂给安全系数算法。
 * 学生由教师物理删除，无 is_deleted 逻辑删除列。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_teacher_student")
public class TeacherStudent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 归属教师会员ID（t_member.id）
     */
    private Long teacherId;

    /**
     * 学生姓名
     */
    private String name;

    // ========== 一、高考基本信息 ==========

    private Short gaokaoYear;

    private String gaokaoProvince;

    /**
     * 高考文化总分（不含政策性照顾加分；投档总分 = score + policyBonus）
     */
    private Integer score;

    /**
     * 政策性照顾加分（默认 0）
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

    private String reformModel;

    // ========== 三、选科信息 ==========

    private String subjectType;

    @TableField("second_subject_type")
    private String secondSubjectType;

    @TableField("third_subject_type")
    private String thirdSubjectType;

    // ========== 四、各科成绩 ==========

    private Integer scoreChinese;

    private Integer scoreMath;

    @TableField("score_foreign_language")
    private Integer scoreForeignLanguage;

    @TableField("score_physics")
    private Integer scorePhysics;

    @TableField("score_chemistry")
    private Integer scoreChemistry;

    @TableField("score_biology")
    private Integer scoreBiology;

    @TableField("score_politics")
    private Integer scorePolitics;

    @TableField("score_history")
    private Integer scoreHistory;

    @TableField("score_geography")
    private Integer scoreGeography;

    @TableField("score_technology")
    private Integer scoreTechnology;

    // ========== 五、外语语种 ==========

    private String foreignLanguage;

    // ========== 六、身体视觉条件 ==========

    private String visionType;

    private Boolean isColorBlind;

    private Boolean isColorWeak;

    private BigDecimal visionLeft;

    private BigDecimal visionRight;

    private Boolean hasSmellDisorder;

    private Boolean isSingleColorRecognizable;

    private String hearing;

    private String infectiousDisease;

    // ========== 七、身体指标 ==========

    private Integer heightCm;

    private BigDecimal weightKg;

    private Boolean isLeftHanded;

    private Boolean hasTattoo;

    private Boolean hasScar;

    private Boolean hasStutter;

    @TableField("fitness_50m")
    private BigDecimal fitness50m;

    @TableField("fitness_long_jump")
    private BigDecimal fitnessLongJump;

    @TableField("fitness_1000m")
    private BigDecimal fitness1000m;

    private Integer fitnessPullup;

    // ========== 八、身份条件 ==========

    private Boolean isFreshGraduate;

    private String ethnicity;

    private LocalDate birthDate;

    private String maritalStatus;

    private String oralExamLevel;

    private String politicalStatus;

    private String householdType;

    private Boolean isPovertyCounty;

    private String householdCountyCode;

    private String schoolCountyCode;

    private Integer localStudyYears;

    private Boolean guardianHouseholdSame;

    private String specialPlanSignupStatus;

    // ========== 九、批次与线差 ==========

    private String batch;

    private Short batchDataYear;

    private Integer batchLineScore;

    private Integer scoreAboveLine;

    // ========== 十、考生画像与约束条件（PDF报告用） ==========

    private String gender;

    private String otherHealthConditions;

    private String politicalReviewStatus;

    private String personalityTraits;

    private Boolean acceptGrassroot;

    private Boolean acceptShiftWork;

    private Boolean acceptNightWork;

    private Boolean acceptBusinessTrip;

    private Boolean acceptRelocation;

    private String interestDirection;

    private String rejectedIndustries;

    private Integer tuitionAffordability;

    private Boolean stayInProvince;

    private String familyResources;

    private String careerDevPath;

    private String rejectedDirections;

    private String intendedMajor;

    private String targetCity;

    private Integer budgetTotal;

    private Boolean acceptAbroad;

    // ========== 审计字段 ==========

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
