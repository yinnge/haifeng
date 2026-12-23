package com.haifeng.app.vo.algorithm;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 高考档案详情 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GaokaoArchiveVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    // ========== 高考基本信息 ==========
    private Short gaokaoYear;
    private String gaokaoProvince;
    /** 文化总分（不含政策性照顾加分） */
    private Integer score;
    private Integer policyBonus;
    private Integer rank;
    private String rankSource;

    // ========== 改革模式 ==========
    private String reformModel;

    // ========== 选科信息 ==========
    private String subjectType;
    private String secondSubjectType;
    private String thirdSubjectType;

    // ========== 各科成绩 ==========
    private Integer scoreChinese;
    private Integer scoreMath;
    private Integer scoreForeignLanguage;
    private Integer scorePhysics;
    private Integer scoreChemistry;
    private Integer scoreBiology;
    private Integer scorePolitics;
    private Integer scoreHistory;
    private Integer scoreGeography;
    /** 技术分数（浙江 7 选 3） */
    private Integer scoreTechnology;

    // ========== 外语语种 ==========
    private String foreignLanguage;
    private String oralExamLevel;

    // ========== 身体视觉条件 ==========
    private String visionType;
    private Boolean isColorBlind;
    private Boolean isColorWeak;
    private Boolean isSingleColorRecognizable;
    private BigDecimal visionLeft;
    private BigDecimal visionRight;
    private Boolean hasSmellDisorder;
    private String hearing;
    private String infectiousDisease;

    // ========== 身体指标 ==========
    private Integer heightCm;
    private BigDecimal weightKg;
    private Boolean isLeftHanded;
    private Boolean hasTattoo;
    private Boolean hasScar;
    private Boolean hasStutter;
    private BigDecimal fitness50m;
    private BigDecimal fitnessLongJump;
    private BigDecimal fitness1000m;
    private Integer fitnessPullup;

    // ========== 身份条件 ==========
    private Boolean isFreshGraduate;
    private String ethnicity;
    private LocalDate birthDate;
    private String maritalStatus;
    private String politicalStatus;
    private String householdType;
    private Boolean isPovertyCounty;
    private String householdCountyCode;
    private String schoolCountyCode;
    private Integer localStudyYears;
    private Boolean guardianHouseholdSame;
    private String specialPlanSignupStatus;

    // ========== 批次与线差 ==========
    private String batch;
    private Short batchDataYear;
    private Integer batchLineScore;
    private Integer scoreAboveLine;

    // ========== 考生画像与约束条件 ==========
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
}
