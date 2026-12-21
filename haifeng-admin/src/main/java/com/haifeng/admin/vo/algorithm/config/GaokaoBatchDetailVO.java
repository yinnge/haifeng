package com.haifeng.admin.vo.algorithm.config;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class GaokaoBatchDetailVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String province;

    private Short year;

    private String batchCode;

    private String stage;

    private String batchName;

    private String volunteerMode;

    private Short groupCount;

    private String eligibilityLineType;

    private Short sortNo;

    private Boolean isDeleted;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;
}
