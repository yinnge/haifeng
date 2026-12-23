package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.*;
import com.haifeng.common.config.JsonbTypeHandler;
import com.haifeng.common.config.StringListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_admission_group", autoResultMap = true)
public class AdmissionGroup {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Long universityId;

    private String universityName;

    private String cityName;

    private Short year;

    private String province;

    private String batch;

    /**
     * 科类（物理类/历史类/文科/理科/不分文理），按首选科目编制；艺体不分首选科目时为不分文理
     */
    private String subjectType;

    private String enrollmentCode;

    private String groupCode;

    private String groupName;

    /** 招生类型（中文统一命名，来源于 t_plan_type_dict.plan_type；历史数据可为空） */
    private String planType;

    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> subjects;

    private String requirementType;

    private String description;

    private Integer majorCount;

    private Integer categoryCount;

    private Integer admissionCount;

    /** 同来源年份全组计划招生人数，由数据库按有效明细汇总。 */
    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Long enrollmentCount;

    private Integer minScore;

    private Integer minRank;

    private BigDecimal avgScore;

    private Integer avgRank;

    private Integer maxScore;

    private Integer maxRank;

    @TableField(typeHandler = JsonbTypeHandler.class)
    private Object history;

    private Boolean isDeleted;

    @Version
    private Integer version;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
