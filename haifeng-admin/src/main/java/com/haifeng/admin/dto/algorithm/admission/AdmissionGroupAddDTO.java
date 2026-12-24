package com.haifeng.admin.dto.algorithm.admission;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdmissionGroupAddDTO {
    @NotBlank(message = "大学名称不能为空")
    @Size(max = 50, message = "大学名称不能超过50个字符")
    private String universityName;

    @NotNull(message = "年份不能为空")
    private Short year;

    @NotBlank(message = "省份不能为空")
    @Size(max = 20, message = "省份不能超过20个字符")
    private String province;

    @NotBlank(message = "批次不能为空")
    @Size(max = 50, message = "批次不能超过50个字符")
    private String batch;

    /** 科类：物理类/历史类/文科/理科/不分文理（合法性与省份改革模式在 service 校验） */
    @NotBlank(message = "科类不能为空")
    @Size(max = 20, message = "科类不能超过20个字符")
    private String subjectType;

    @Size(max = 30, message = "招生代码不能超过30个字符")
    private String enrollmentCode;

    @NotBlank(message = "专业组代码不能为空")
    @Size(max = 30, message = "专业组代码不能超过30个字符")
    private String groupCode;

    @Size(max = 100, message = "专业组名称不能超过100个字符")
    private String groupName;

    @NotBlank(message = "招生类型不能为空")
    @Size(max = 50, message = "招生类型不能超过50个字符")
    private String planType;

    /** 选科要求（subjects / requirementType）由专业明细维护，专业组取并集展示，不接受手工写入。 */
    private String description;
}
