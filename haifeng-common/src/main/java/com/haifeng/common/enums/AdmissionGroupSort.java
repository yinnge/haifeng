package com.haifeng.common.enums;

/** 专业组可显式选择的排序方式；未传时使用默认复合排序。 */
public enum AdmissionGroupSort {
    SAFETY_ASC,
    SAFETY_DESC,
    ENROLLMENT_COUNT_ASC,
    ENROLLMENT_COUNT_DESC,
    /** 旧请求兼容值，现按计划招生人数升序。 */
    @Deprecated
    ADMISSION_COUNT_ASC,
    /** 旧请求兼容值，现按计划招生人数降序。 */
    @Deprecated
    ADMISSION_COUNT_DESC,
    RECOMMENDATION_RATE_ASC,
    RECOMMENDATION_RATE_DESC;

    public boolean isEnrollmentCountAscending() {
        return this == ENROLLMENT_COUNT_ASC || this == ADMISSION_COUNT_ASC;
    }

    public boolean isEnrollmentCountDescending() {
        return this == ENROLLMENT_COUNT_DESC || this == ADMISSION_COUNT_DESC;
    }

    public boolean isSafety() {
        return this == SAFETY_ASC || this == SAFETY_DESC;
    }

    public boolean isRecommendationRate() {
        return this == RECOMMENDATION_RATE_ASC || this == RECOMMENDATION_RATE_DESC;
    }
}
