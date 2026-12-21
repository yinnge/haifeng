package com.haifeng.admin.dto.algorithm.config;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ScoreLineQueryDTO extends BasePageQueryDTO {

    @Size(max = 20, message = "省份长度不能超过20")
    private String province;

    @Min(value = 2000, message = "年份不能早于2000")
    @Max(value = 2100, message = "年份不能超过2100")
    private Short year;

    @Size(max = 20, message = "科类长度不能超过20")
    private String subjectType;

    @Size(max = 30, message = "分数线类型长度不能超过30")
    private String lineType;

    private Integer score;

    private Integer rankLine;

    @Size(max = 20, message = "分数线口径长度不能超过20")
    private String caliber;

    private Boolean isDeleted;
}
