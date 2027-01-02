package com.haifeng.admin.vo.company;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class EnterpriseRecruitmentEventVO {
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long enterpriseId;

    private String enterpriseName;
    private String title;
    private String type;
    private List<String> tags;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String school;
    private String venue;
    private List<String> targetMajors;
    private List<String> positionNames;
    private Boolean isClosed;
    private Boolean isDeleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
