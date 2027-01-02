package com.haifeng.common.mapper.algorithm.query;

import lombok.Builder;
import lombok.Value;

/** 组内专业明细是否命中当前明细级筛选条件。 */
@Value
@Builder
public class AdmissionMajorMatchFlag {
    Integer id;
    Boolean matched;
}
