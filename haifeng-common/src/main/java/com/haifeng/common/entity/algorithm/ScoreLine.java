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
 * 高考分数线实体（本科线 / 特控线 / 专科线等）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_score_line")
public class ScoreLine {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 省份（中文名称） */
    private String province;

    /** 年份 */
    private Short year;

    /** 科类（物理类/历史类/文科/理科/不分文理） */
    private String subjectType;

    /** 分数线类型（本科线/特控线/专科线等） */
    private String lineType;

    /** 分数线 */
    private Integer score;

    /** 分数线对应位次 */
    private Integer rankLine;

    /** 分数线口径 */
    private String caliber;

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
