package com.haifeng.admin.dto.algorithm.admission;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PlanTypeDictAddDTO {

    @NotBlank(message = "招生类型不能为空")
    @Size(max = 50, message = "招生类型不能超过50个字符")
    private String planType;

    @Min(value = 0, message = "排序号不能为负数")
    private Integer sortOrder = 0;

    @NotNull(message = "启用状态不能为空")
    private Boolean isActive = true;
}
