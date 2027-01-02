package com.haifeng.admin.excel.company;

import com.alibaba.excel.annotation.ExcelProperty;
import com.haifeng.admin.converter.OffsetDateTimeConverter;
import com.haifeng.admin.excel.university.StringArrayConverter;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 招聘活动导入DTO（Sheet：招聘活动）
 * 企业名称必填，用于按名称解析 enterprise_id；数组列支持中英文逗号分隔。
 */
@Data
public class EnterpriseRecruitmentEventExcelDTO {

    @ExcelProperty("企业名称")
    private String enterpriseName;

    @ExcelProperty("活动名称")
    private String title;

    @ExcelProperty("活动类型")
    private String type;

    @ExcelProperty(value = "活动标签", converter = StringArrayConverter.class)
    private List<String> tags;

    @ExcelProperty(value = "开始时间", converter = OffsetDateTimeConverter.class)
    private OffsetDateTime startTime;

    @ExcelProperty(value = "结束时间", converter = OffsetDateTimeConverter.class)
    private OffsetDateTime endTime;

    @ExcelProperty("学校")
    private String school;

    @ExcelProperty("地点")
    private String venue;

    @ExcelProperty(value = "面向专业", converter = StringArrayConverter.class)
    private List<String> targetMajors;

    @ExcelProperty(value = "关联岗位", converter = StringArrayConverter.class)
    private List<String> positionNames;

    @ExcelProperty("是否关停")
    private String isClosedText;
}
