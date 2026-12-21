package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * 高考批次字典实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_batch")
public class GaokaoBatch {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 省份（中文名称） */
    private String province;

    /** 年份 */
    private Short year;

    /** 批次编码（如 BENKE_TIQIAN / BENKE，可扩展） */
    private String batchCode;

    /** 提前批分段（如 A/B/C，可为空） */
    private String stage;

    /** 批次名称 */
    private String batchName;

    /** 志愿模式：PARALLEL / SEQUENTIAL / SINGLE */
    private String volunteerMode;

    /** 志愿/专业组数量 */
    private Short groupCount;

    /** 该批次资格线类型（关联 t_score_line.line_type） */
    private String eligibilityLineType;

    /** 排序值 */
    private Short sortNo;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    @TableField("is_deleted")
    private Boolean isDeleted;

    @Version
    private Integer version;
}
