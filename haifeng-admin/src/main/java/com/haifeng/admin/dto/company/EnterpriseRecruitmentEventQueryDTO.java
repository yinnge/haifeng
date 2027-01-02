package com.haifeng.admin.dto.company;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class EnterpriseRecruitmentEventQueryDTO extends BasePageQueryDTO {
    private Long enterpriseId;
    private String title;
    private String type;
    private String school;
    private Boolean isClosed;
}
