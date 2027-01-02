package com.haifeng.admin.dto.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 新增企业招聘活动
 * 数据库与业务层均不做字段取值/枚举限制，由填报方自由填写。
 */
@Data
public class EnterpriseRecruitmentEventAddDTO {

    @NotNull(message = "企业ID不能为空")
    private Long enterpriseId;

    @NotBlank(message = "活动名称不能为空")
    private String title;

    private String type;
    private List<String> tags;
    private OffsetDateTime startTime;
    private OffsetDateTime endTime;
    private String school;
    private String venue;
    private List<String> targetMajors;
    private List<String> positionNames;
    private Boolean isClosed;
}
