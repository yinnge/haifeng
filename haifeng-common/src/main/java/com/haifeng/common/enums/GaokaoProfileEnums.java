package com.haifeng.common.enums;

import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;

import java.util.Map;
import java.util.Set;

/**
 * 高考档案受控取值集合（与 t_member_gaokao 的 CHECK 约束一一对应）。
 * <p>值为 null 表示未填写，一律视为合法；非 null 必须落在对应集合中。</p>
 */
public final class GaokaoProfileEnums {

    /** GB 3304 民族代码（56 个民族 + 99 其他） */
    public static final Set<String> ETHNICITY_CODES = Set.of(
            "01", "02", "03", "04", "05", "06", "07", "08", "09", "10",
            "11", "12", "13", "14", "15", "16", "17", "18", "19", "20",
            "21", "22", "23", "24", "25", "26", "27", "28", "29", "30",
            "31", "32", "33", "34", "35", "36", "37", "38", "39", "40",
            "41", "42", "43", "44", "45", "46", "47", "48", "49", "50",
            "51", "52", "53", "54", "55", "56", "99"
    );

    /** 受控字段 -> 允许取值。key 为数据库下划线字段名。 */
    public static final Map<String, Set<String>> ALLOWED_VALUES = Map.ofEntries(
            Map.entry("vision_type", Set.of("裸眼", "矫正")),
            Map.entry("oral_exam_level", Set.of("优", "良", "合格", "不合格", "未考")),
            Map.entry("special_plan_signup_status", Set.of("未报名", "待审核", "通过", "不通过")),
            Map.entry("hearing", Set.of("正常", "听力异常", "听力障碍")),
            Map.entry("infectious_disease", Set.of("无", "乙肝", "结核", "其他")),
            Map.entry("marital_status", Set.of("未婚", "已婚")),
            Map.entry("rank_source", Set.of("系统查询", "用户自定义")),
            Map.entry("political_review_status", Set.of("合格", "不合格", "未政审")),
            Map.entry("political_status", Set.of("党员", "预备党员", "团员", "群众")),
            Map.entry("household_type", Set.of("农村户籍", "城镇户籍"))
    );

    private GaokaoProfileEnums() {
    }

    /**
     * 校验受控字段取值；null 或空串视为未填写（直接放行）。
     *
     * @param field 数据库下划线字段名
     * @param value 待校验值
     * @throws BusinessException 取值不在允许集合内
     */
    public static void validate(String field, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        Set<String> allowed = ALLOWED_VALUES.get(field);
        if (allowed != null && !allowed.contains(value)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), field + "取值不合法");
        }
        if ("ethnicity".equals(field) && !ETHNICITY_CODES.contains(value)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "民族代码不合法（须为 GB 3304 两位代码）");
        }
    }

    /** 判断给定字段的取值是否合法（null/空串视为合法）。 */
    public static boolean isValid(String field, String value) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        Set<String> allowed = ALLOWED_VALUES.get(field);
        if (allowed != null) {
            return allowed.contains(value);
        }
        if ("ethnicity".equals(field)) {
            return ETHNICITY_CODES.contains(value);
        }
        return true;
    }
}
