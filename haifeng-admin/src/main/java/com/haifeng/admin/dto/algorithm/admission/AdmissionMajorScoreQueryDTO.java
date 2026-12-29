package com.haifeng.admin.dto.algorithm.admission;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AdmissionMajorScoreQueryDTO extends BasePageQueryDTO {
    private Integer groupId;

    @Size(max = 50)
    private String majorCode;

    @Size(max = 50)
    private String majorName;

    /** 大学名称（模糊匹配所属专业组的大学名，与专业代码/专业名称为 OR 关系）。 */
    @Size(max = 50)
    private String universityName;

    private String educationLevel;
    /** 选科要求类型筛选（明细级）。 */
    private String requirementType;
    private Boolean isDeleted;
}
