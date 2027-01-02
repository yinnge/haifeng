package com.haifeng.app.vo.algorithm.admission;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 一条跨组招生专业结果，沿用组内明细字段并补充院校和专业组身份及冗余展示字段。 */
@Data
@Builder
public class AdmissionMajorSearchPageVO {

    @JsonUnwrapped
    private AdmissionMajorPageVO major;

    private Integer groupId;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long universityId;
    private String universityName;
    private String universityImageUrl;
    private String universityProvinceName;
    private String universityCityName;
    private String universityCategory;
    private String universityNature;
    private String universityEducationLevel;
    private Boolean universityHasDoctorate;
    private Boolean universityHasMaster;
    private String universityDepartment;
    private List<String> universityTags;
    private List<String> universityFamousUnion;
    private BigDecimal recommendationRate;

    private String cityName;
    private String groupCode;
    private String groupName;
    private String planType;
    private String enrollmentCode;
    private String groupSubjectType;
    private List<String> groupSubjects;
    private String groupRequirementType;
    private String groupDescription;
    private String batch;
    private Short sourceYear;
    private boolean historicalReference;
    private Integer admissionCount;
    private Integer enrollmentCount;
}
