package com.haifeng.admin.dto.company;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 修改企业招聘活动（enterpriseId 不传则不调整所属企业）
 */
@Data
public class EnterpriseRecruitmentEventUpdateDTO {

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
