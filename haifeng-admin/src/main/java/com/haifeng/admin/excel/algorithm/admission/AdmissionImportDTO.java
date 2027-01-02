package com.haifeng.admin.excel.algorithm.admission;

import com.alibaba.excel.annotation.ExcelProperty;
import com.haifeng.common.converter.ExcelIntegerConverter;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AdmissionImportDTO {

    // ==================== 专业组字段 ====================
    @ExcelProperty("大学名")
    private String universityName;

    /**
     * 分数年份：这一行录取分数实际所属年份（写入明细 history[].year）。
     * 注意与「专业组统一年份」区分——专业组 year 由服务端常量注入，不取此值。
     */
    @ExcelProperty("年份")
    private Short scoreYear;

    @ExcelProperty("省份")
    private String province;

    @ExcelProperty("批次")
    private String batch;

    /**
     * 科类：物理类/历史类/文科/理科/不分文理（按首选科目编制；艺体不分首选科目时填不分文理）。
     * 必填，且须符合该省该分数年份的改革模式；导入写库时会自动归一到专业组统一年份的改革模式口径，
     * 例如旧高考年份的文科/理科会分别落到统一年份的 3+1+2 历史类/物理类（或 3+3 的不分文理）。
     */
    @ExcelProperty("科类")
    private String subjectType;

    @ExcelProperty("省招代码")
    private String enrollmentCode;

    @ExcelProperty("专业组代码")
    private String groupCode;

    @ExcelProperty("专业组名称")
    private String groupName;

    /** 招生类型（必填，必须命中启用中的 t_plan_type_dict.plan_type） */
    @ExcelProperty("招生类型")
    private String planType;

    @ExcelProperty("专业组简介")
    private String groupDescription;

    @ExcelProperty("科目")
    private String subjectsStr;

    @ExcelProperty("选科类型")
    private String requirementType;

    // ==================== 专业明细字段 ====================
    @ExcelProperty("专业代码")
    private String majorCode;

    @ExcelProperty("专业名称")
    private String majorName;

    @ExcelProperty("层次")
    private String educationLevel;

    @ExcelProperty("学制")
    private String duration;

    /**
     * 学费（人民币元/年），可空；仅接受 0 到 2147483647 的整数数值或纯数字文本。
     * 0 表示免学费；不接受单位、千位分隔符或小数文本。
     */
    @ExcelProperty(value = "学费", converter = AdmissionTuitionExcelConverter.class)
    private Integer tuition;

    @ExcelProperty("专业简介")
    private String majorDescription;

    /**
     * 二级专业：招生大类/试验班包含的真实专业名，中英文逗号分隔。
     * 每个元素必须精确等于 t_major.major_name（导入时白名单校验，幻觉名丢弃并告警）。
     * 列可缺省；仅在库中 extra_major_names 为空时补齐，不覆盖已有值。
     */
    @ExcelProperty("二级专业")
    private String secondaryMajors;

    @ExcelProperty("报考限制条件")
    private String constraintsStr;

    @ExcelProperty(value = "录取人数", converter = ExcelIntegerConverter.class)
    private Integer admissionCount;

    /** 招生人数（计划招生）：与录取人数对称，每年一条写入明细 history，暂无数据时可缺省。 */
    @ExcelProperty(value = "招生人数", converter = ExcelIntegerConverter.class)
    private Integer enrollmentCount;

    @ExcelProperty(value = "最低分", converter = ExcelIntegerConverter.class)
    private Integer minScore;

    @ExcelProperty("中位分")
    private BigDecimal avgScore;

    @ExcelProperty(value = "最高分", converter = ExcelIntegerConverter.class)
    private Integer maxScore;

    @ExcelProperty(value = "最低位次", converter = ExcelIntegerConverter.class)
    private Integer minRank;

    @ExcelProperty(value = "中位位次", converter = ExcelIntegerConverter.class)
    private Integer avgRank;

    @ExcelProperty(value = "最高位次", converter = ExcelIntegerConverter.class)
    private Integer maxRank;
}
