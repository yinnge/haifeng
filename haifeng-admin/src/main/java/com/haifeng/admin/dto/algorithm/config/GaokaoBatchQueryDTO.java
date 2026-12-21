package com.haifeng.admin.dto.algorithm.config;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class GaokaoBatchQueryDTO extends BasePageQueryDTO {

    @Size(max = 20, message = "省份长度不能超过20")
    private String province;

    @Min(value = 2000, message = "年份不能早于2000")
    @Max(value = 2100, message = "年份不能超过2100")
    private Short year;

    @Size(max = 30, message = "批次编码长度不能超过30")
    private String batchCode;

    @Size(max = 10, message = "批次分段长度不能超过10")
    private String stage;

    @Size(max = 50, message = "批次名称长度不能超过50")
    private String batchName;

    @Size(max = 20, message = "志愿模式长度不能超过20")
    private String volunteerMode;

    @Size(max = 30, message = "资格线类型长度不能超过30")
    private String eligibilityLineType;

    private Boolean isDeleted;
}
