package com.haifeng.admin.dto.algorithm.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ScoreLineAddDTO {

    @NotBlank(message = "省份不能为空")
    @Size(max = 20, message = "省份长度不能超过20")
    private String province;

    @NotNull(message = "年份不能为空")
    @Min(value = 2000, message = "年份不能早于2000")
    @Max(value = 2100, message = "年份不能超过2100")
    private Short year;

    @NotBlank(message = "科类不能为空")
    @Size(max = 20, message = "科类长度不能超过20")
    private String subjectType;

    @NotBlank(message = "分数线类型不能为空")
    @Size(max = 30, message = "分数线类型长度不能超过30")
    private String lineType;

    @NotNull(message = "分数线不能为空")
    @Min(value = 0, message = "分数线不能小于0")
    @Max(value = 900, message = "分数线不能超过900")
    private Integer score;

    @Min(value = 0, message = "位次线不能小于0")
    @Max(value = 9999999, message = "位次线不能超过9999999")
    private Integer rankLine;

    @Size(max = 20, message = "分数线口径长度不能超过20")
    private String caliber;
}
