package com.haifeng.admin.vo.company;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@Data
public class EnterpriseDetailVO {
    @JsonSerialize(using = ToStringSerializer.class)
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
    private Boolean isDeleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 上级企业ID（主公司为 null） */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long parentId;
    private String foundedDate;
    private String leader;
    private String creditCode;

    // Tab2: 岗位列表
    private List<EnterprisePositionVO> positions;

    /**
     * 排序权重（越大越靠前，C 端热点优先展示）
     */
    private Integer sortOrder;
}
