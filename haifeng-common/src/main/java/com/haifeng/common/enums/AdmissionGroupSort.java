package com.haifeng.common.enums;

/** 专业组可显式选择的排序方式；未传时使用默认复合排序。 */
public enum AdmissionGroupSort {
    SAFETY_ASC,
    SAFETY_DESC,
    ADMISSION_COUNT_ASC,
    ADMISSION_COUNT_DESC,
    RECOMMENDATION_RATE_ASC,
    RECOMMENDATION_RATE_DESC;

    public boolean isSafety() {
        return this == SAFETY_ASC || this == SAFETY_DESC;
    }

    public boolean isRecommendationRate() {
        return this == RECOMMENDATION_RATE_ASC || this == RECOMMENDATION_RATE_DESC;
    }
}
