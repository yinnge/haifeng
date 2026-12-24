package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.service.algorithm.ProvinceReformService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 专业明细选科要求（requirement_type + subjects）的统一校验口径。
 * <p>
 * 科目白名单统一为 7 门（含浙江「技术」），全省份适用；后续 4+3 等 3+3 变体沿用同一科目池，
 * 不再新增改革模式。另兼容传统科类标记「文科」「理科」（须单独填写）。
 */
public final class AdmissionSubjectRequirementValidator {

    private AdmissionSubjectRequirementValidator() {
    }

    /** 7 门选考科目，与 V95 的 t_province_reform.subject_pool 上限一致。 */
    public static final List<String> ELECTIVE_SUBJECTS = ProvinceReformService.ALL_ELECTIVE_SUBJECTS;

    /** 允许的科目取值：7 门选考科目 + 传统科类标记。 */
    public static final List<String> ALLOWED_SUBJECTS = List.of(
            "物理", "化学", "生物", "政治", "历史", "地理", "技术", "文科", "理科");

    public static final Set<String> VALID_REQUIREMENT_TYPES =
            Set.of("不限", "2选1", "3选1", "必选1", "必选2", "必选3");

    private static final int MAX_SUBJECTS = 6;

    /** 单条新增/修改使用：校验不通过抛 BusinessException(400)。 */
    public static Validated validate(String requirementType, List<String> subjects) {
        String error = validateForImport(requirementType, subjects);
        if (error != null) {
            throw new BusinessException(400, error);
        }
        return new Validated(normalizeRequirementType(requirementType), normalizeSubjects(subjects));
    }

    /** Excel 导入使用：返回行级错误描述，null 表示校验通过。 */
    public static String validateForImport(String requirementType, List<String> subjects) {
        String reqType = normalizeRequirementType(requirementType);
        if (!VALID_REQUIREMENT_TYPES.contains(reqType)) {
            return "选科类型[" + requirementType + "]不合法，只允许：不限/2选1/3选1/必选1/必选2/必选3";
        }
        List<String> normalized = normalizeSubjects(subjects);
        if (normalized.size() > MAX_SUBJECTS) {
            return "科目数量不能超过" + MAX_SUBJECTS + "个";
        }
        for (String subject : normalized) {
            if (!ALLOWED_SUBJECTS.contains(subject)) {
                return "科目[" + subject + "]不合法，只允许：" + String.join("/", ALLOWED_SUBJECTS);
            }
        }
        if ((normalized.contains("文科") || normalized.contains("理科")) && normalized.size() != 1) {
            return "传统文科或理科必须单独填写，不能与其他科目混填";
        }
        if (!normalized.isEmpty()) {
            int count = normalized.size();
            switch (reqType) {
                case "2选1", "必选2" -> {
                    if (count != 2) return "选科类型[" + reqType + "]需要2个科目，实际" + count + "个";
                }
                case "3选1", "必选3" -> {
                    if (count != 3) return "选科类型[" + reqType + "]需要3个科目，实际" + count + "个";
                }
                case "必选1" -> {
                    if (count != 1) return "选科类型[必选1]需要1个科目，实际" + count + "个";
                }
                default -> {
                    // 「不限」不限制科目数量
                }
            }
        }
        return null;
    }

    public static String normalizeRequirementType(String requirementType) {
        return requirementType == null || requirementType.isBlank() ? "不限" : requirementType.trim();
    }

    /** 去空白、丢弃空元素并去重，保持原有顺序。 */
    public static List<String> normalizeSubjects(List<String> subjects) {
        if (subjects == null || subjects.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String subject : subjects) {
            if (subject != null && !subject.isBlank()) {
                normalized.add(subject.trim());
            }
        }
        return List.copyOf(normalized);
    }

    public record Validated(String requirementType, List<String> subjects) {
    }
}
