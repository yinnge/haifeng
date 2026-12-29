package com.haifeng.admin.vo.algorithm.admission;

import lombok.Data;
import java.util.List;

@Data
public class AdmissionMajorScoreListVO {
    private Integer id;
    private Integer groupId;
    private String universityName;
    private String majorCode;
    private String majorName;
    private String educationLevel;
    private List<String> subjects;
    private String requirementType;
    private List<Object> history;
    private Boolean isDeleted;
}
