package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.*;
import com.haifeng.common.config.JsonbTypeHandler;
import com.haifeng.common.config.StringListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_admission_major_score", autoResultMap = true)
public class AdmissionMajorScore {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Integer groupId;

    /** 所属专业组的大学名（仅查询联表带出，不持久化）。 */
    @TableField(exist = false)
    private String universityName;

    private Long majorId;

    private String majorCode;

    private String majorName;

    private String educationLevel;

    private String duration;

    /** 学费（人民币元/年）；null 表示未知，0 表示免学费。 */
    private Integer tuition;

    private String description;

    /** 大类/试验班包含的真实专业名；元素须精确等于 t_major.major_name，见 V90。 */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> extraMajorNames;

    /** 选科科目数组（V98）：精确选科匹配以明细为准。 */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> subjects;

    /** 选科要求类型（V98）：不限/2选1/3选1/必选1/必选2/必选3。 */
    private String requirementType;

    @TableField(typeHandler = JsonbTypeHandler.class)
    private Object history;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> constraints;

    private Boolean isDeleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
