package com.haifeng.admin.dto.algorithm.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class ProvinceReformAddDTO {
    @NotBlank(message = "省份不能为空")
    @Size(max = 20, message = "省份长度不能超过20")
    private String province;

    @Min(value = 1977, message = "改革年份不能早于1977")
    @Max(value = 2100, message = "改革年份不能超过2100")
    private Short reformYear;

    @Size(max = 20, message = "改革模式长度不能超过20")
    private String reformModel;

    /** 高考总分满分（海南 900 / 上海 660 / 默认 750）；新增时不传默认 750，修改时不传保持原值 */
    @Min(value = 100, message = "高考总分满分不能小于100")
    @Max(value = 1000, message = "高考总分满分不能超过1000")
    private Short totalScore;

    /** 单科成绩是否为标准分（海南）；新增时不传默认 false，修改时不传保持原值 */
    private Boolean scoreStandardized;

    /**
     * 3+3 选考科目池（物理/化学/生物/政治/历史/地理/技术，至少 3 门）。
     * 修改时：不传 = 保持原值；传空数组 = 恢复默认六科。
     */
    @Size(max = 7, message = "选考科目池最多7门")
    private List<@NotBlank @Size(max = 10) String> subjectPool;
}
