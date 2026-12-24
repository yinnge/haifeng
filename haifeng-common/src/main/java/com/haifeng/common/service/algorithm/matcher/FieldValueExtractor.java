package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.entity.algorithm.MemberGaokao;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 字段值提取器
 * 从 MemberGaokao 中根据字段名提取对应的值
 */
@Component
public class FieldValueExtractor {

    private static final Map<String, Function<MemberGaokao, Object>> FIELD_GETTERS = new HashMap<>();

    /** 单科成绩字段。标准分省份（海南）的单科不是原始分，引用这些字段的约束不能参与判断。 */
    public static final Set<String> SUBJECT_SCORE_FIELDS = Set.of(
            "score_chinese", "score_math", "score_foreign_language",
            "score_physics", "score_chemistry", "score_biology",
            "score_politics", "score_history", "score_geography", "score_technology");

    static {
        // 身体视觉条件
        FIELD_GETTERS.put("vision_type", MemberGaokao::getVisionType);
        FIELD_GETTERS.put("is_color_blind", MemberGaokao::getIsColorBlind);
        FIELD_GETTERS.put("is_color_weak", MemberGaokao::getIsColorWeak);
        FIELD_GETTERS.put("is_single_color_recognizable", MemberGaokao::getIsSingleColorRecognizable);
        FIELD_GETTERS.put("vision_left", MemberGaokao::getVisionLeft);
        FIELD_GETTERS.put("vision_right", MemberGaokao::getVisionRight);
        FIELD_GETTERS.put("has_smell_disorder", MemberGaokao::getHasSmellDisorder);
        FIELD_GETTERS.put("hearing", MemberGaokao::getHearing);
        FIELD_GETTERS.put("infectious_disease", MemberGaokao::getInfectiousDisease);

        // 身体指标
        FIELD_GETTERS.put("height_cm", MemberGaokao::getHeightCm);
        FIELD_GETTERS.put("weight_kg", MemberGaokao::getWeightKg);
        FIELD_GETTERS.put("is_left_handed", MemberGaokao::getIsLeftHanded);
        FIELD_GETTERS.put("has_tattoo", MemberGaokao::getHasTattoo);
        FIELD_GETTERS.put("has_scar", MemberGaokao::getHasScar);
        FIELD_GETTERS.put("has_stutter", MemberGaokao::getHasStutter);
        FIELD_GETTERS.put("fitness_50m", MemberGaokao::getFitness50m);
        FIELD_GETTERS.put("fitness_long_jump", MemberGaokao::getFitnessLongJump);
        FIELD_GETTERS.put("fitness_1000m", MemberGaokao::getFitness1000m);
        FIELD_GETTERS.put("fitness_pullup", MemberGaokao::getFitnessPullup);

        // 身份条件
        FIELD_GETTERS.put("is_fresh_graduate", MemberGaokao::getIsFreshGraduate);
        FIELD_GETTERS.put("ethnicity", MemberGaokao::getEthnicity);
        FIELD_GETTERS.put("birth_date", MemberGaokao::getBirthDate);
        FIELD_GETTERS.put("marital_status", MemberGaokao::getMaritalStatus);
        FIELD_GETTERS.put("oral_exam_level", MemberGaokao::getOralExamLevel);
        FIELD_GETTERS.put("political_status", MemberGaokao::getPoliticalStatus);
        FIELD_GETTERS.put("household_type", MemberGaokao::getHouseholdType);
        FIELD_GETTERS.put("is_poverty_county", MemberGaokao::getIsPovertyCounty);
        FIELD_GETTERS.put("household_county_code", MemberGaokao::getHouseholdCountyCode);
        FIELD_GETTERS.put("school_county_code", MemberGaokao::getSchoolCountyCode);
        FIELD_GETTERS.put("local_study_years", MemberGaokao::getLocalStudyYears);
        FIELD_GETTERS.put("guardian_household_same", MemberGaokao::getGuardianHouseholdSame);
        FIELD_GETTERS.put("special_plan_signup_status", MemberGaokao::getSpecialPlanSignupStatus);

        // 外语
        FIELD_GETTERS.put("foreign_language", MemberGaokao::getForeignLanguage);

        // 选科
        FIELD_GETTERS.put("subject_type", MemberGaokao::getSubjectType);
        FIELD_GETTERS.put("second_subject_type", MemberGaokao::getSecondSubjectType);
        FIELD_GETTERS.put("third_subject_type", MemberGaokao::getThirdSubjectType);

        // 高考基本信息
        FIELD_GETTERS.put("gender", MemberGaokao::getGender);
        FIELD_GETTERS.put("gaokao_year", MemberGaokao::getGaokaoYear);
        FIELD_GETTERS.put("gaokao_province", MemberGaokao::getGaokaoProvince);
        FIELD_GETTERS.put("score", MemberGaokao::getScore);
        FIELD_GETTERS.put("policy_bonus", MemberGaokao::getPolicyBonus);
        FIELD_GETTERS.put("rank", MemberGaokao::getRank);
        FIELD_GETTERS.put("rank_source", MemberGaokao::getRankSource);
        FIELD_GETTERS.put("reform_model", MemberGaokao::getReformModel);

        // 各科成绩
        FIELD_GETTERS.put("score_chinese", MemberGaokao::getScoreChinese);
        FIELD_GETTERS.put("score_math", MemberGaokao::getScoreMath);
        FIELD_GETTERS.put("score_foreign_language", MemberGaokao::getScoreForeignLanguage);
        FIELD_GETTERS.put("score_physics", MemberGaokao::getScorePhysics);
        FIELD_GETTERS.put("score_chemistry", MemberGaokao::getScoreChemistry);
        FIELD_GETTERS.put("score_biology", MemberGaokao::getScoreBiology);
        FIELD_GETTERS.put("score_politics", MemberGaokao::getScorePolitics);
        FIELD_GETTERS.put("score_history", MemberGaokao::getScoreHistory);
        FIELD_GETTERS.put("score_geography", MemberGaokao::getScoreGeography);
        FIELD_GETTERS.put("score_technology", MemberGaokao::getScoreTechnology);

        // 批次信息
        FIELD_GETTERS.put("batch", MemberGaokao::getBatch);
        FIELD_GETTERS.put("batch_data_year", MemberGaokao::getBatchDataYear);
        FIELD_GETTERS.put("batch_line_score", MemberGaokao::getBatchLineScore);
        FIELD_GETTERS.put("score_above_line", MemberGaokao::getScoreAboveLine);

        // 考生画像与约束条件
        FIELD_GETTERS.put("other_health_conditions", MemberGaokao::getOtherHealthConditions);
        FIELD_GETTERS.put("political_review_status", MemberGaokao::getPoliticalReviewStatus);
        FIELD_GETTERS.put("tuition_affordability", MemberGaokao::getTuitionAffordability);
        FIELD_GETTERS.put("intended_major", MemberGaokao::getIntendedMajor);
        FIELD_GETTERS.put("target_city", MemberGaokao::getTargetCity);
        FIELD_GETTERS.put("budget_total", MemberGaokao::getBudgetTotal);
        FIELD_GETTERS.put("accept_abroad", MemberGaokao::getAcceptAbroad);
        FIELD_GETTERS.put("accept_grassroot", MemberGaokao::getAcceptGrassroot);
        FIELD_GETTERS.put("accept_shift_work", MemberGaokao::getAcceptShiftWork);
        FIELD_GETTERS.put("accept_night_work", MemberGaokao::getAcceptNightWork);
        FIELD_GETTERS.put("accept_business_trip", MemberGaokao::getAcceptBusinessTrip);
        FIELD_GETTERS.put("accept_relocation", MemberGaokao::getAcceptRelocation);
        FIELD_GETTERS.put("interest_direction", MemberGaokao::getInterestDirection);
        FIELD_GETTERS.put("rejected_industries", MemberGaokao::getRejectedIndustries);
        FIELD_GETTERS.put("stay_in_province", MemberGaokao::getStayInProvince);
        FIELD_GETTERS.put("family_resources", MemberGaokao::getFamilyResources);
        FIELD_GETTERS.put("career_dev_path", MemberGaokao::getCareerDevPath);
        FIELD_GETTERS.put("rejected_directions", MemberGaokao::getRejectedDirections);
        FIELD_GETTERS.put("personality_traits", MemberGaokao::getPersonalityTraits);
    }

    /**
     * 从档案中提取字段值
     *
     * @param gaokao    用户高考档案
     * @param fieldName 字段名（下划线命名）
     * @return 字段值，字段不存在返回 null
     */
    public Object extract(MemberGaokao gaokao, String fieldName) {
        if (gaokao == null || fieldName == null) {
            return null;
        }
        Function<MemberGaokao, Object> getter = FIELD_GETTERS.get(fieldName);
        if (getter == null) {
            return null;
        }
        return getter.apply(gaokao);
    }
}
