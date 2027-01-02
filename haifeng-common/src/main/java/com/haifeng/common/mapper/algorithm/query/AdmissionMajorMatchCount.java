package com.haifeng.common.mapper.algorithm.query;

import lombok.Builder;
import lombok.Value;

/** 专业组内命中/未命中当前明细级筛选条件的专业数量。 */
@Value
@Builder
public class AdmissionMajorMatchCount {
    Integer groupId;
    Long matchedCount;
    Long otherCount;
}
