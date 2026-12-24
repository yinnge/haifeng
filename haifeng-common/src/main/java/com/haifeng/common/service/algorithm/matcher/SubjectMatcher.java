package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Component
public class SubjectMatcher {

    private static final Map<String, List<String>> TRADITIONAL_SUBJECTS = Map.of(
            "理科", List.of("物理", "化学", "生物"),
            "文科", List.of("历史", "政治", "地理")
    );

    /** 转成目录查询与展示共用的科目集合；不修改档案中的原始科类。 */
    public List<String> resolveComparableSubjects(MemberGaokao gaokao) {
        String firstSubject = gaokao.getSubjectType();
        List<String> subjects = new ArrayList<>(gaokao.resolveAllSubjects().stream()
                .filter(subject -> !subject.isBlank())
                .filter(subject -> !TRADITIONAL_SUBJECTS.containsKey(subject))
                .distinct()
                .toList());
        List<String> traditional = firstSubject == null ? null : TRADITIONAL_SUBJECTS.get(firstSubject);
        if (traditional != null) {
            subjects = new ArrayList<>(traditional);
            subjects.add(firstSubject);
            return subjects;
        }
        for (Map.Entry<String, List<String>> entry : TRADITIONAL_SUBJECTS.entrySet()) {
            if (subjects.size() == entry.getValue().size() && subjects.containsAll(entry.getValue())) {
                subjects.add(entry.getKey());
                break;
            }
        }
        return subjects;
    }

    /** 组级展示并集的匹配（仅用于兼容既有调用；精确判定请用 matchAny）。 */
    public SubjectMatchResult match(MemberGaokao gaokao, AdmissionGroup group) {
        return match(gaokao, group.getRequirementType(), group.getSubjects());
    }

    /** 单条专业明细的精确选科匹配。 */
    public SubjectMatchResult match(MemberGaokao gaokao, AdmissionMajorScore major) {
        return match(gaokao, major.getRequirementType(), major.getSubjects());
    }

    /**
     * 方案 A：组内只要存在一条有效明细满足考生选科，该组即视为匹配。
     * 空组不误杀（保持可见），与组级 subjects 为空时的既有语义一致。
     */
    public SubjectMatchResult matchAny(MemberGaokao gaokao, AdmissionGroup group,
                                       List<AdmissionMajorScore> majors) {
        if (majors == null || majors.isEmpty()) {
            return SubjectMatchResult.ok();
        }
        LinkedHashSet<String> reasons = new LinkedHashSet<>();
        for (AdmissionMajorScore major : majors) {
            if (major == null || Boolean.TRUE.equals(major.getIsDeleted())) {
                continue;
            }
            SubjectMatchResult result = match(gaokao, major);
            if (result.isMatch()) {
                return SubjectMatchResult.ok();
            }
            if (result.getReason() != null) {
                reasons.add(result.getReason());
            }
        }
        if (reasons.isEmpty()) {
            return SubjectMatchResult.ok();
        }
        return SubjectMatchResult.fail("组内无符合选科要求的专业：" + String.join("；", reasons));
    }

    private SubjectMatchResult match(MemberGaokao gaokao, String reqType, List<String> subjects) {
        if (subjects == null || subjects.isEmpty()) {
            return SubjectMatchResult.ok();
        }

        List<String> userSubjects = resolveComparableSubjects(gaokao);
        // 传统目录用单个文科/理科标明科类，即使没有额外选考要求，也必须先匹配科类。
        if (subjects.size() == 1 && subjects.get(0) != null
                && TRADITIONAL_SUBJECTS.containsKey(subjects.get(0))) {
            return userSubjects.containsAll(subjects) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("需符合传统" + subjects.get(0) + "科目组合");
        }

        if ("不限".equals(reqType)) {
            return SubjectMatchResult.ok();
        }
        if ("2选1".equals(reqType) || "3选1".equals(reqType)) {
            return subjects.stream().anyMatch(userSubjects::contains) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("需从 " + String.join("/", subjects) + " 中选考至少1门");
        }
        if ("必选1".equals(reqType) || "必选2".equals(reqType) || "必选3".equals(reqType)) {
            return userSubjects.containsAll(subjects) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("必须选考 " + String.join("、", subjects));
        }
        return SubjectMatchResult.fail("选科要求未配置或不受支持");
    }
}
