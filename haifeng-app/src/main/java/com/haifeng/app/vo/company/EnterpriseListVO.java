package com.haifeng.app.vo.company;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * C 端企业列表 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnterpriseListVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 雪花 ID：序列化为字符串，避免前端 JS Number 精度丢失 */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /** 上级企业ID（主公司为 NULL，分公司指向主公司；序列化为字符串） */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long parentId;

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

    /** 成立日期（工商展示信息） */
    private String foundedDate;

    /** 负责人（工商展示信息） */
    private String leader;

    /** 统一社会信用代码（工商展示信息） */
    private String creditCode;

    /** 更新时间：C 端「信息更新 YYYY-MM」展示口径 */
    private OffsetDateTime updatedAt;
}
