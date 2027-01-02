package com.haifeng.app.vo.algorithm.admission;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/** 院校优先：某个命中专业组的专业明细，按是否命中明细级条件拆分。 */
@Data
@Builder
public class AdmissionUniversityGroupMajorsVO {

    private Integer groupId;
    private List<AdmissionMajorPageVO> matched;
    private List<AdmissionMajorPageVO> other;
}
