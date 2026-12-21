package com.haifeng.admin.excel.algorithm.config;

import com.alibaba.excel.annotation.ExcelProperty;
import com.haifeng.common.converter.ExcelIntegerConverter;
import lombok.Data;

@Data
public class ScoreLineImportDTO {

    @ExcelProperty("省份")
    private String province;

    @ExcelProperty("年份")
    private Short year;

    @ExcelProperty("科类")
    private String subjectType;

    @ExcelProperty("分数线类型")
    private String lineType;

    @ExcelProperty(value = "分数线", converter = ExcelIntegerConverter.class)
    private Integer score;

    @ExcelProperty(value = "位次线", converter = ExcelIntegerConverter.class)
    private Integer rankLine;

    @ExcelProperty("分数线口径")
    private String caliber;
}
