package com.haifeng.admin.vo.algorithm.admission;

import lombok.Data;
import java.time.OffsetDateTime;
import java.util.List;

@Data
public class AdmissionMajorScoreDetailVO {
    private Integer id;
    private Integer groupId;
    private Long majorId;
    private String majorCode;
    private String majorName;
    private String educationLevel;
    private String duration;
    /** 学费（人民币元/年）；null 表示未知，0 表示免学费。 */
    private Integer tuition;
    private String description;
    private List<Object> history;
    private List<String> constraints;
    private List<String> subjects;
    private String requirementType;
    private Boolean isDeleted;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
