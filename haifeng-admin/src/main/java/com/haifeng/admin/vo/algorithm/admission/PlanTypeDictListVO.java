package com.haifeng.admin.vo.algorithm.admission;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class PlanTypeDictListVO {
    private Long id;
    private String planType;
    private Integer sortOrder;
    private Boolean isActive;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
