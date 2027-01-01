package com.haifeng.common.util;

import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.enums.ReformModelEnum;

import java.util.List;
import java.util.Set;

/**
 * 科类（招生计划/位次/批次线的编制口径）解析工具。
 *
 * <p>档案里的 {@code subjectType} 存的是「首选科目」原值（物理/历史/文科/理科/3+3 的任一选考科目），
 * 而 t_score_rank / t_score_line / t_admission_group 的 {@code subject_type} 存的是科类
 * （物理类/历史类/文科/理科/不分文理）。两者口径不同，查表前必须经本工具转换。</p>
 *
 * <p>艺术/体育类按首选科目归科类，而不是按报考类别：部分省份艺体计划不分首选科目，
 * 这类专业组的科类填「不分文理」，对所有考生可见。</p>
 */
public final class SubjectCategoryUtil {

    public static final String PHYSICS = "物理类";
    public static final String HISTORY = "历史类";
    public static final String ARTS = "文科";
    public static final String SCIENCE = "理科";
    public static final String UNIFIED = "不分文理";

    /** 全部合法科类（与 t_admission_group.chk_ag_subject_type 保持一致） */
    public static final Set<String> ALL = Set.of(PHYSICS, HISTORY, ARTS, SCIENCE, UNIFIED);

    private static final Set<String> TRADITIONAL_ALLOWED = Set.of(ARTS, SCIENCE, UNIFIED);
    private static final Set<String> THREE_ONE_TWO_ALLOWED = Set.of(PHYSICS, HISTORY, UNIFIED);
    private static final Set<String> THREE_THREE_ALLOWED = Set.of(UNIFIED);

    private SubjectCategoryUtil() {
    }

    /** 按档案的改革模式 + 首选科目解析科类。 */
    public static String resolve(MemberGaokao gaokao) {
        return gaokao == null ? null : resolve(gaokao.getReformModel(), gaokao.getSubjectType());
    }

    /**
     * 解析科类。
     * <ul>
     *   <li>传统文理：文科 / 理科 原样返回；</li>
     *   <li>3+1+2：物理 → 物理类，历史 → 历史类；</li>
     *   <li>3+3：一律不分文理。</li>
     * </ul>
     * 已经是科类口径的值（如物理类）原样返回；改革模式缺失时按首选科目推断。
     *
     * @return 科类；首选科目为空或无法识别时返回 null
     */
    public static String resolve(String reformModel, String firstSubject) {
        String subject = firstSubject == null ? null : firstSubject.trim();
        if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel)) {
            return UNIFIED;
        }
        if (subject == null || subject.isEmpty()) {
            return null;
        }
        if (ALL.contains(subject)) {
            return subject;
        }
        if ("物理".equals(subject)) {
            return PHYSICS;
        }
        if ("历史".equals(subject)) {
            return HISTORY;
        }
        // 改革模式未知时，其余单科只可能来自 3+3
        return reformModel == null ? UNIFIED : null;
    }

    /**
     * 将科类归一到指定年份的改革模式口径。
     * <ul>
     *   <li>3+1+2：理科/物理 → 物理类，文科/历史 → 历史类；</li>
     *   <li>3+3：一律不分文理；</li>
     *   <li>传统文理或未配置：物理类/物理 → 理科，历史类/历史 → 文科；</li>
     *   <li>无法识别的值原样返回，由上游枚举校验负责拦截。</li>
     * </ul>
     */
    public static String normalizeToReformModel(String category, String reformModel) {
        if (category == null) {
            return null;
        }
        String trimmed = category.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel)) {
            return UNIFIED;
        }
        if (ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(reformModel)) {
            return switch (trimmed) {
                case SCIENCE, PHYSICS, "物理" -> PHYSICS;
                case ARTS, HISTORY, "历史" -> HISTORY;
                case UNIFIED -> UNIFIED;
                default -> trimmed;
            };
        }
        return switch (trimmed) {
            case PHYSICS, SCIENCE, "物理" -> SCIENCE;
            case HISTORY, ARTS, "历史" -> ARTS;
            case UNIFIED -> UNIFIED;
            default -> trimmed;
        };
    }

    /** 某改革模式下专业组允许填写的科类（admin 导入校验用）。 */
    public static Set<String> allowedFor(String reformModel) {
        if (ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(reformModel)) {
            return THREE_ONE_TWO_ALLOWED;
        }
        if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel)) {
            return THREE_THREE_ALLOWED;
        }
        return TRADITIONAL_ALLOWED;
    }

    /** 考生可见的专业组科类：本科类 + 不分文理。科类未知时返回 null（调用方决定是否放行）。 */
    public static List<String> visibleGroupCategories(String userCategory) {
        if (userCategory == null) {
            return null;
        }
        return UNIFIED.equals(userCategory) ? List.of(UNIFIED) : List.of(userCategory, UNIFIED);
    }

    /** 专业组科类对考生是否可见。任一侧科类缺失时不拦截（与列表查询不过滤的口径一致）。 */
    public static boolean isVisible(String groupCategory, String userCategory) {
        if (groupCategory == null || userCategory == null || UNIFIED.equals(groupCategory)) {
            return true;
        }
        return groupCategory.equals(userCategory);
    }
}
