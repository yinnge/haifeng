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
 * 高考批次字典实体（批次名称 -> 资格线类型的最小映射）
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

    /** 批次名称（与专业组/档案中的 batch 中文名称对应，如 提前批A类） */
    private String batchName;

    /** 该批次资格线类型（关联 t_score_line.line_type） */
    private String eligibilityLineType;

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
