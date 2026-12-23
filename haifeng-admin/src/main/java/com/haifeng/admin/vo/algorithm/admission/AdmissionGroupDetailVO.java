package com.haifeng.admin.vo.algorithm.admission;

import lombok.Data;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
public class AdmissionGroupDetailVO {
    private Integer id;
    private Long universityId;
    private String universityName;
    private String cityName;
    private Short year;
    private String province;
    private String batch;
    /** 科类：物理类/历史类/文科/理科/不分文理 */
    private String subjectType;
    private String enrollmentCode;
    private String groupCode;
    private String groupName;
    private String planType;
    private List<String> subjects;
    private String requirementType;
    private String description;
    private Integer majorCount;
    private Integer categoryCount;
    private Integer admissionCount;
    private Integer minScore;
    private Integer minRank;
    private BigDecimal avgScore;
    private Integer avgRank;
    private Integer maxScore;
    private Integer maxRank;
    private List<Object> history;
    private Boolean isDeleted;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
