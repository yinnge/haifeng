package com.haifeng.common.entity.company;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.haifeng.common.config.StringListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 企业招聘活动（企业一对多）
 * 数据库不做枚举/取值限制；状态按开始/结束时间实时计算，isClosed 供人工关停。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_enterprise_recruitment_event", autoResultMap = true)
public class EnterpriseRecruitmentEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 企业ID（逻辑外键） */
    private Long enterpriseId;

    /** 活动名称 */
    private String title;

    /** 活动类型（自由文本） */
    private String type;

    /** 活动标签数组（如：线下、2027届） */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> tags;

    /** 开始时间 */
    private OffsetDateTime startTime;

    /** 结束时间 */
    private OffsetDateTime endTime;

    /** 学校 */
    private String school;

    /** 地点 */
    private String venue;

    /** 面向专业数组 */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> targetMajors;

    /** 关联岗位名称数组（文本展示，不做 id 跳转） */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> positionNames;

    /** 是否人工关停 */
    private Boolean isClosed;

    private Boolean isDeleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
