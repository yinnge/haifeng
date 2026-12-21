package com.haifeng.admin.excel.algorithm.config;

import com.alibaba.excel.annotation.ExcelProperty;
import com.haifeng.common.converter.ExcelIntegerConverter;
import lombok.Data;

@Data
public class GaokaoBatchImportDTO {

    @ExcelProperty("省份")
    private String province;

    @ExcelProperty("年份")
    private Short year;

    @ExcelProperty("批次编码")
    private String batchCode;

    @ExcelProperty("批次分段")
    private String stage;

    @ExcelProperty("批次名称")
    private String batchName;

    @ExcelProperty("志愿模式")
    private String volunteerMode;

    @ExcelProperty(value = "专业组数", converter = ExcelIntegerConverter.class)
    private Integer groupCount;

    @ExcelProperty("资格线类型")
    private String eligibilityLineType;

    @ExcelProperty(value = "排序", converter = ExcelIntegerConverter.class)
    private Integer sortNo;
}
