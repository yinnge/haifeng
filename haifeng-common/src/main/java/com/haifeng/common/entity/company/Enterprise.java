package com.haifeng.common.entity.company;

import com.baomidou.mybatisplus.annotation.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_enterprise", autoResultMap = true)
public class Enterprise {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String cityName;

    private String enterpriseName;

    private String enterpriseNature;

    private String enterpriseType;

    private String logoUrl;

    private String officialWebsite;

    private String region;

    private String enterpriseScale;

    private String mainBusiness;

    private String enterpriseIntro;

    private String recruitmentStatus;

    /** 上级企业ID（逻辑外键，主公司为 NULL，分公司指向主公司） */
    private Long parentId;

    /** 成立日期 */
    private String foundedDate;

    /** 负责人 */
    private String leader;

    /** 统一社会信用代码 */
    private String creditCode;

    private Boolean isDeleted;

    /** 排序权重（越大越靠前，C 端热点优先展示） */
    @TableField("sort_order")
    private Integer sortOrder;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
