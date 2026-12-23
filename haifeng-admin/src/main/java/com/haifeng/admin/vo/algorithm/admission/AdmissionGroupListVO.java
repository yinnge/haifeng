package com.haifeng.admin.vo.algorithm.admission;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class AdmissionGroupListVO {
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
    /** 招生类型（历史数据可为空，Admin 端显示未分类） */
    private String planType;
    private List<String> subjects;
    private String requirementType;
    private Integer majorCount;
    private Integer admissionCount;
    private Integer minScore;
    private Integer minRank;
    private BigDecimal avgScore;
    private Boolean isDeleted;
}
