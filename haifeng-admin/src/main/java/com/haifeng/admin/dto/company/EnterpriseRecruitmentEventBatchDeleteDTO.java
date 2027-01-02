package com.haifeng.admin.dto.company;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class EnterpriseRecruitmentEventBatchDeleteDTO {
    @NotEmpty(message = "请选择要删除的招聘活动")
    @Size(max = 100, message = "单次最多删除100条")
    private List<Long> ids;
}
