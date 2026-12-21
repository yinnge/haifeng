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
            "score_chinese", "score_math", "score_english",
            "score_physics", "score_chemistry", "score_biology",
            "score_politics", "score_history", "score_geography", "score_technology");

    static {
        // 身体视觉条件
        FIELD_GETTERS.put("is_color_blind", MemberGaokao::getIsColorBlind);
        FIELD_GETTERS.put("is_color_weak", MemberGaokao::getIsColorWeak);
        FIELD_GETTERS.put("vision_left", MemberGaokao::getVisionLeft);
        FIELD_GETTERS.put("vision_right", MemberGaokao::getVisionRight);
        FIELD_GETTERS.put("has_smell_disorder", MemberGaokao::getHasSmellDisorder);

        // 身体指标
        FIELD_GETTERS.put("height_cm", MemberGaokao::getHeightCm);
        FIELD_GETTERS.put("weight_kg", MemberGaokao::getWeightKg);
        FIELD_GETTERS.put("is_left_handed", MemberGaokao::getIsLeftHanded);
        FIELD_GETTERS.put("has_tattoo", MemberGaokao::getHasTattoo);
        FIELD_GETTERS.put("has_scar", MemberGaokao::getHasScar);
        FIELD_GETTERS.put("has_stutter", MemberGaokao::getHasStutter);

        // 身份条件
        FIELD_GETTERS.put("is_fresh_graduate", MemberGaokao::getIsFreshGraduate);
        FIELD_GETTERS.put("political_status", MemberGaokao::getPoliticalStatus);
        FIELD_GETTERS.put("household_type", MemberGaokao::getHouseholdType);
        FIELD_GETTERS.put("is_poverty_county", MemberGaokao::getIsPovertyCounty);

        // 外语
        FIELD_GETTERS.put("foreign_language", MemberGaokao::getForeignLanguage);

        // 选科
        FIELD_GETTERS.put("subject_type", MemberGaokao::getSubjectType);

        // 高考基本信息
        FIELD_GETTERS.put("gender", MemberGaokao::getGender);
        FIELD_GETTERS.put("gaokao_year", MemberGaokao::getGaokaoYear);
        FIELD_GETTERS.put("gaokao_province", MemberGaokao::getGaokaoProvince);
        FIELD_GETTERS.put("score", MemberGaokao::getScore);
        FIELD_GETTERS.put("rank", MemberGaokao::getRank);
        FIELD_GETTERS.put("reform_model", MemberGaokao::getReformModel);

        // 各科成绩
        FIELD_GETTERS.put("score_chinese", MemberGaokao::getScoreChinese);
        FIELD_GETTERS.put("score_math", MemberGaokao::getScoreMath);
        FIELD_GETTERS.put("score_english", MemberGaokao::getScoreEnglish);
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
