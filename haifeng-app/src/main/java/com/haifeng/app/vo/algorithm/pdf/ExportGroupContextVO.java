package com.haifeng.app.vo.algorithm.pdf;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.haifeng.app.vo.algorithm.wish.WishExportMajorVO;
import com.haifeng.common.entity.major.MajorDetail;
import com.haifeng.common.entity.major.MajorPostgradDirection;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 导出专业组上下文（PDF 三维度聚合共享）
 * <p>携带专业组定位信息及其可导出专业列表，供 university / city / major 三个维度聚合使用。
 * 仅含 is_exported=true 的专业；若可导出专业列表为空，该组在 {@code getExportGroupContexts} 阶段已被过滤。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExportGroupContextVO {

    /** 专业组快照ID（t_wish_group_snapshot.id） */
    private Integer groupSnapshotId;

    /** 院校ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long universityId;

    /** 院校名称 */
    private String universityName;

    /** 城市名（唯一，用于 CityService.detailByName） */
    private String cityName;

    /** 专业组排序（group_sort_order） */
    private Integer groupSortOrder;

    /** 专业组代码 */
    private String groupCode;

    /** 专业组名称 */
    private String groupName;

    /** 招生类型（中文，普通值不展示） */
    private String planType;

    /** 该组下可导出的专业列表（is_exported=true，按 major_sort_order 升序） */
    private List<WishExportMajorVO> exportableMajors;

    /** 城市增强数据（产业/GDP/薪资等，供 AI 分析与 PDF 展示） */
    private CityEnrichmentVO cityEnrichment;

    /** 院校详细信息（从 University entity 获取，供第六部分：大学专项拆解） */
    private UniversityInfoVO universityInfo;

    /** 专业详情（从 MajorDetail 获取，供第七部分：专业专项拆解） */
    private MajorDetail majorDetail;

    /** 研究生方向列表（从 MajorPostgradDirection 获取） */
    private List<MajorPostgradDirection> postgradDirections;
}
