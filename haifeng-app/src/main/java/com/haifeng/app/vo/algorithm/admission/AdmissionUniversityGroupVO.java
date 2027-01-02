package com.haifeng.app.vo.algorithm.admission;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.Builder;
import lombok.Data;

/** 院校卡片内的命中专业组摘要，附加组内“筛选结果/组内其他专业”数量。 */
@Data
@Builder
public class AdmissionUniversityGroupVO {

    @JsonUnwrapped
    private AdmissionGroupPageVO group;

    private Integer matchedMajorCount;
    private Integer otherMajorCount;
}
