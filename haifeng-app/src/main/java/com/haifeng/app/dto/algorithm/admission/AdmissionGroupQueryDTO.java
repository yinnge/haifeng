package com.haifeng.app.dto.algorithm.admission;

import com.haifeng.common.enums.AdmissionGroupSort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

/** 专业组分页查询。多选项使用连续的索引参数（如 tags[0]）可以原样传递选项值。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdmissionGroupQueryDTO extends GuestArchiveQueryDTO {

    @NotBlank(message = "批次不能为空")
    @Size(max = 50, message = "批次名称不能超过50字")
    private String batch;

    private Boolean subjectFilter = false;

    @Size(max = 50, message = "院校名称不能超过50字")
    private String universityName;

    @Size(max = 50, message = "城市名称不能超过50字")
    private String cityName;

    @Size(max = 100, message = "专业组名称不能超过100字")
    private String groupName;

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

    /** 不传时按安全系数降序、录取人数降序。 */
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
