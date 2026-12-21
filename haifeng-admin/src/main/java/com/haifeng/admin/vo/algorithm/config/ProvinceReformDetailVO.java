package com.haifeng.admin.vo.algorithm.config;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@Data
public class ProvinceReformDetailVO {
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String province;
    private Short reformYear;
    private String reformModel;
    /** 高考总分满分 */
    private Short totalScore;
    /** 单科成绩是否为标准分 */
    private Boolean scoreStandardized;
    /** 3+3 选考科目池（null = 默认六科） */
    private List<String> subjectPool;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Integer version;
}
