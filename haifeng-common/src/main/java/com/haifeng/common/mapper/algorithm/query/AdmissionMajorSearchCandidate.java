package com.haifeng.common.mapper.algorithm.query;

import lombok.Builder;
import lombok.Value;

/** 跨组专业查询的轻量投影；历史明细由调用方按需回查。 */
@Value
@Builder
public class AdmissionMajorSearchCandidate {
    Integer id;
    Integer groupId;
    Short sourceYear;
    String batch;
    Integer admissionCount;
    Integer enrollmentCount;
}
