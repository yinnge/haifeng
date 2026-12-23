package com.haifeng.app.dto.algorithm.admission;

import com.haifeng.common.enums.AdmissionGroupSort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

/**
 * 招生分页查询。默认匹配档案选科，历史参数 subjectFilter 不再参与查询。
 * 多选项可使用连续的索引参数（如 tags[0]）原样传递选项值。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdmissionGroupQueryDTO extends GuestArchiveQueryDTO {

    @NotBlank(message = "批次不能为空")
    @Size(max = 50, message = "批次名称不能超过50字")
    private String batch;

    /** 只保留无额外选科要求的组；不影响默认的档案选科匹配。 */
    private boolean unrestrictedSubjectsOnly;

    /** 所列科目必须全部是专业组明确要求必选的科目。 */
    @Size(min = 1, max = 3, message = "必选科目须选择1到3门；不筛选时省略该参数")
    private List<@NotBlank @Size(max = 10) String> requiredSubjects;

    /** 招生明细命中任一包含限制，使用约束字典 code。 */
    @Size(min = 1, max = 50, message = "包含的报考限制须选择1到50项；不筛选时省略该参数")
    private List<@NotBlank @Size(max = 50) String> includeConstraintCodes;

    /** 招生明细命中任一排除限制，即不入选。 */
    @Size(min = 1, max = 50, message = "排除的报考限制须选择1到50项；不筛选时省略该参数")
    private List<@NotBlank @Size(max = 50) String> excludeConstraintCodes;

    /** 年学费下限（元/年，含），不传则不设下限。 */
    @PositiveOrZero(message = "最低学费不能小于0")
    private Integer minTuition;

    /** 年学费上限（元/年，含），不传则不设上限。 */
    @PositiveOrZero(message = "最高学费不能小于0")
    private Integer maxTuition;

    @AssertTrue(message = "最低学费不能高于最高学费")
    public boolean isTuitionRangeValid() {
        return minTuition == null || maxTuition == null || minTuition <= maxTuition;
    }

    @Size(max = 50, message = "院校名称不能超过50字")
    private String universityName;

    @Size(max = 50, message = "城市名称不能超过50字")
    private String cityName;

    @Size(max = 100, message = "专业组名称不能超过100字")
    private String groupName;

    /** 招生类型（字典中文值），多选时同一字段内任一命中（OR），与其他条件 AND。 */
    @Size(min = 1, max = 50, message = "招生类型须选择1到50项；不筛选时省略该参数")
    private List<@NotBlank(message = "招生类型不能为空") @Size(max = 50, message = "招生类型不能超过50字") String> planTypes;

    @Size(max = 30, message = "招生代码不能超过30字")
    private String enrollmentCode;

    /** 安全系数下界（含），可选；null = 不限 */
    @DecimalMin(value = "0.0", message = "最小安全系数不能小于0")
    @DecimalMax(value = "1.0", message = "最小安全系数不能超过1")
    private BigDecimal minSafetyLevel;

    /** 安全系数上界（不含），可选；null = 不限 */
    @DecimalMin(value = "0.0", message = "最大安全系数不能小于0")
    @DecimalMax(value = "1.0", message = "最大安全系数不能超过1")
    private BigDecimal maxSafetyLevel;

    /** 不传时按安全系数降序、计划招生人数降序。 */
    private AdmissionGroupSort sort;

    /** 所选专业目录 ID，不是招生明细 ID；同字段内任一命中即可。 */
    @Size(min = 1, max = 100, message = "专业筛选须选择1到100个专业；不限时省略该参数")
    private List<@NotNull @Positive Long> catalogMajorIds;

    /** 院校所在地，例：locations[0].provinceName=浙江&locations[0].cities=杭州。 */
    @Size(max = 50)
    private List<@NotNull @Valid Location> locations;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 100) String> tags;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 100) String> famousUnion;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 50) String> nature;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 50) String> educationLevel;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 50) String> category;

    @Size(max = 100)
    private List<@NotBlank @Size(max = 100) String> department;

    /** 当前轮次下院校任一学科的精确评级；多选 OR。 */
    @Size(max = 9, message = "最多选择9个学科评级")
    private List<@NotNull @Pattern(regexp = "[ABC][+-]?", message = "学科评级不合法") String> evaluationGrades;

    @Data
    public static class Location {
        @NotBlank(message = "选择院校所在地时必须提供省份")
        @Size(max = 50)
        private String provinceName;

        /** 不传城市表示全省。 */
        @Size(max = 100)
        private List<@NotBlank @Size(max = 50) String> cities;
    }
}
