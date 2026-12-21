package com.haifeng.admin.excel.algorithm.admission;

import com.alibaba.excel.converters.Converter;
import com.alibaba.excel.enums.CellDataTypeEnum;
import com.alibaba.excel.metadata.GlobalConfiguration;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.metadata.data.WriteCellData;
import com.alibaba.excel.metadata.property.ExcelContentProperty;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** 学费专用转换器：不截断小数、不舍入、不默默丢弃非法值。 */
public class AdmissionTuitionExcelConverter implements Converter<Integer> {

    public static final String INVALID_MESSAGE =
            "学费（元/年）可留空，否则须填写 0 到 2147483647 的整数数值或纯数字文本，不带单位";

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    @Override
    public Class<?> supportJavaTypeKey() {
        return Integer.class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        // 字段级转换器，数值和文本都在 convertToJavaData 中校验。
        return null;
    }

    @Override
    public Integer convertToJavaData(ReadCellData<?> cellData, ExcelContentProperty contentProperty,
                                     GlobalConfiguration globalConfiguration) {
        try {
            return switch (cellData.getType()) {
                case EMPTY -> null;
                case NUMBER -> parseNumber(cellData);
                case STRING, DIRECT_STRING -> parseText(cellData.getStringValue());
                default -> throw new IllegalArgumentException(INVALID_MESSAGE);
            };
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException(INVALID_MESSAGE, e);
        }
    }

    private Integer parseNumber(ReadCellData<?> cellData) {
        // EasyExcel 的 getNumberValue() 已按 Excel 精度舍入，校验必须使用舍入前的值。
        BigDecimal value = cellData.getOriginalNumberValue();
        if (value == null) {
            value = cellData.getNumberValue();
        }
        int amount = value.intValueExact();
        if (amount < 0) {
            throw new IllegalArgumentException(INVALID_MESSAGE);
        }
        return amount;
    }

    private Integer parseText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        if (!DIGITS.matcher(value).matches()) {
            throw new IllegalArgumentException(INVALID_MESSAGE);
        }
        return Integer.valueOf(value);
    }

    @Override
    public WriteCellData<?> convertToExcelData(Integer value, ExcelContentProperty contentProperty,
                                               GlobalConfiguration globalConfiguration) {
        return value == null ? new WriteCellData<>(CellDataTypeEnum.EMPTY)
                : new WriteCellData<>(BigDecimal.valueOf(value));
    }
}
