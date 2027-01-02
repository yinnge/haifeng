package com.haifeng.app.vo.company;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * C 端企业招聘活动 VO
 * 状态不落库，由前端按 startTime / endTime / isClosed 实时计算。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnterpriseRecruitmentEventVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 雪花 ID：序列化为字符串，避免前端 JS Number 精度丢失 */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String title;
    private String type;
    private List<String> tags;
    private OffsetDateTime startTime;
    private OffsetDateTime endTime;
    private String school;
    private String venue;
    private List<String> targetMajors;
    private List<String> positionNames;

    /** 是否人工关停 */
    private Boolean isClosed;

    private OffsetDateTime updatedAt;
}
