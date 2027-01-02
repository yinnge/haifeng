package com.haifeng.app.vo.algorithm.admission;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 院校优先：按院校聚合后的顶部摘要与命中专业组列表。 */
@Data
@Builder
public class AdmissionUniversityPageVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long universityId;

    private String universityName;
    private String universityImageUrl;
    private String provinceName;
    private String cityName;
    private String category;
    private String nature;
    private String educationLevel;
    private BigDecimal recommendationRate;
    private Boolean hasDoctorate;
    private Boolean hasMaster;
    private String department;
    private List<String> tags;
    private List<String> famousUnion;

    /** 命中专业组中的最高有效安全系数；全部为缺/禁时为 null。 */
    private BigDecimal safetyLevel;
    private String levelShort;
    private String safetyDescription;
    private Boolean firstYear;

    /** 命中专业组录取人数合计；任一组缺失时为 null。 */
    private Long admissionCountTotal;
    /** 命中专业组计划招生人数合计；任一组缺失时为 null。 */
    private Long enrollmentCountTotal;

    /** 最高安全系数对应的专业组；全部为缺/禁时取切换条第一组。 */
    private Integer representativeGroupId;

    /** 代表专业组的历年分数/计划/录取，整行来自同一专业组。 */
    private List<YearScoreVO> historyScores;

    private List<AdmissionUniversityGroupVO> groups;
}
