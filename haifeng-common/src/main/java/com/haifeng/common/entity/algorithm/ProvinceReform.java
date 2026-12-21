package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.*;
import com.haifeng.common.config.StringListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 省份高考改革配置实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_province_reform", autoResultMap = true)
public class ProvinceReform {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 省份名称
     */
    private String province;

    /**
     * 改革年份
     */
    private Short reformYear;

    /**
     * 改革模式（如：3+3、3+1+2）
     */
    private String reformModel;

    /**
     * 高考总分满分（海南 900 标准分 / 上海 660 / 其余 750）。仅用于输入校验，不参与安全系数计算
     */
    private Short totalScore;

    /**
     * 单科成绩是否为标准分（海南：单科 [60, 300]）。为真时单科成绩约束不触发
     */
    private Boolean scoreStandardized;

    /**
     * 3+3 选考科目池；null = 默认六科，浙江为 7 选 3（含技术）。
     * updateStrategy=ALWAYS：允许后台把科目池清回 null（恢复默认六科），
     * updateById 前实体均从库中读出，不会误把已有值覆盖为 null。
     */
    @TableField(typeHandler = StringListTypeHandler.class, updateStrategy = FieldStrategy.ALWAYS)
    private List<String> subjectPool;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @Version
    private Integer version;
}
