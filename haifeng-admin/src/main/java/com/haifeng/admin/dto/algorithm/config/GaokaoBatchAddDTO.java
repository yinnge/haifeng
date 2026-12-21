package com.haifeng.admin.dto.algorithm.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GaokaoBatchAddDTO {

    @NotBlank(message = "省份不能为空")
    @Size(max = 20, message = "省份长度不能超过20")
    private String province;

    @NotNull(message = "年份不能为空")
    @Min(value = 2000, message = "年份不能早于2000")
    @Max(value = 2100, message = "年份不能超过2100")
    private Short year;

    @NotBlank(message = "批次编码不能为空")
    @Size(max = 30, message = "批次编码长度不能超过30")
    private String batchCode;

    @Size(max = 10, message = "批次分段长度不能超过10")
    private String stage;

    @NotBlank(message = "批次名称不能为空")
    @Size(max = 50, message = "批次名称长度不能超过50")
    private String batchName;

    @NotBlank(message = "志愿模式不能为空")
    @Pattern(regexp = "PARALLEL|SEQUENTIAL|SINGLE", message = "志愿模式只能是 PARALLEL / SEQUENTIAL / SINGLE")
    private String volunteerMode;

    @Min(value = 1, message = "专业组数不能小于1")
    @Max(value = 9999, message = "专业组数不能超过9999")
    private Short groupCount;

    @NotBlank(message = "资格线类型不能为空")
    @Size(max = 30, message = "资格线类型长度不能超过30")
    private String eligibilityLineType;

    @Min(value = 0, message = "排序值不能小于0")
    @Max(value = 9999, message = "排序值不能超过9999")
    private Short sortNo;
}
