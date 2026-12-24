package com.haifeng.admin.dto.algorithm.admission;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class AdmissionMajorScoreAddDTO {
    public static final String TUITION_RANGE_MESSAGE = "学费（元/年）必须为 0 到 2147483647 的整数";

    @NotNull(message = "专业组ID不能为空")
    private Integer groupId;

    @NotNull(message = "年份不能为空")
    private Integer year;

    private Long majorId;

    @NotBlank(message = "专业代码不能为空")
    private String majorCode;

    @NotBlank(message = "专业名称不能为空")
    private String majorName;

    private String educationLevel;
    private String duration;
    /** 学费（人民币元/年）；新增可不填，修改时 null 表示保持原值，0 表示免学费。 */
    @PositiveOrZero(message = TUITION_RANGE_MESSAGE)
    @JsonDeserialize(using = AdmissionTuitionJsonDeserializer.class)
    private Integer tuition;
    private String description;
    private Integer admissionCount;
    /** 招生人数（计划招生）：与录取人数对称，写入 history 每年一条。 */
    private Integer enrollmentCount;
    private Integer minScore;
    private Integer minRank;
    private BigDecimal avgScore;
    private Integer avgRank;
    private Integer maxScore;
    private Integer maxRank;
    @Size(max = 20, message = "报考限制条件数量不能超过20")
    private List<@Size(max = 100, message = "报考限制条件名称长度不能超过100") String> constraints;

    /** 选科科目数组（V98）：7 门科目池（含技术），兼容文科/理科；明细级精确选科要求。 */
    @Size(max = 6, message = "科目数量不能超过6个")
    private List<@Size(max = 10, message = "科目名称长度不能超过10") String> subjects;

    /** 选科要求类型（V98）：不限/2选1/3选1/必选1/必选2/必选3。 */
    @Size(max = 10, message = "选科要求类型不能超过10个字符")
    private String requirementType;

    /**
     * 可选：多年度分数数组（优先于平铺分数字段）。
     * <p>元素结构：{ year, admissionCount, enrollmentCount, minScore, minRank, avgScore, avgRank, maxScore, maxRank }。
     * 新增时整体作为 history；修改时整体替换 history（以表单提交为准）。
     */
    private List<Map<String, Object>> history;
}
