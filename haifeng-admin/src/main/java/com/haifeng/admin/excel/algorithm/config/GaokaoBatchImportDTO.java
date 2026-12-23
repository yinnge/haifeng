package com.haifeng.admin.excel.algorithm.config;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class GaokaoBatchImportDTO {

    @ExcelProperty("省份")
    private String province;

    @ExcelProperty("年份")
    private Short year;

    @ExcelProperty("批次名称")
    private String batchName;

    @ExcelProperty("资格线类型")
    private String eligibilityLineType;
}
