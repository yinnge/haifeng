package com.haifeng.app.vo.algorithm.admission;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

/** 一条跨组招生专业结果，沿用组内明细字段并补充院校和专业组身份。 */
public record AdmissionMajorSearchPageVO(
        @JsonUnwrapped AdmissionMajorPageVO major,
        Integer groupId,
        @JsonSerialize(using = ToStringSerializer.class) Long universityId,
        String universityName,
        String groupCode,
        String groupName,
        String planType,
        String enrollmentCode,
        String batch,
        Short sourceYear,
        boolean historicalReference,
        Integer admissionCount,
        Integer enrollmentCount,
        BigDecimal recommendationRate) {
}
