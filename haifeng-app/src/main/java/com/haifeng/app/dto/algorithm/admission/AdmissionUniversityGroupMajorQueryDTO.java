package com.haifeng.app.dto.algorithm.admission;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 院校优先下按专业组懒加载组内专业明细，沿用当前查询的筛选条件。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdmissionUniversityGroupMajorQueryDTO extends AdmissionGroupQueryDTO {

    @NotNull(message = "专业组ID不能为空")
    @Min(value = 1, message = "专业组ID必须大于0")
    private Integer groupId;
}
