package com.haifeng.admin.dto.algorithm.admission;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class PlanTypeDictQueryDTO extends BasePageQueryDTO {

    @Size(max = 50, message = "招生类型不能超过50个字符")
    private String planType;

    private Boolean isActive;
}
