package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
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

    public SubjectMatchResult match(MemberGaokao gaokao, AdmissionGroup group) {
        List<String> groupSubjects = group.getSubjects();
        if (groupSubjects == null || groupSubjects.isEmpty()) {
            return SubjectMatchResult.ok();
        }

        List<String> userSubjects = resolveComparableSubjects(gaokao);
        // 传统目录用单个文科/理科标明科类，即使没有额外选考要求，也必须先匹配科类。
        if (groupSubjects.size() == 1 && groupSubjects.get(0) != null
                && TRADITIONAL_SUBJECTS.containsKey(groupSubjects.get(0))) {
            return userSubjects.containsAll(groupSubjects) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("需符合传统" + groupSubjects.get(0) + "科目组合");
        }

        String reqType = group.getRequirementType();
        if ("不限".equals(reqType)) {
            return SubjectMatchResult.ok();
        }
        if ("2选1".equals(reqType) || "3选1".equals(reqType)) {
            return groupSubjects.stream().anyMatch(userSubjects::contains) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("需从 " + String.join("/", groupSubjects) + " 中选考至少1门");
        }
        if ("必选1".equals(reqType) || "必选2".equals(reqType) || "必选3".equals(reqType)) {
            return userSubjects.containsAll(groupSubjects) ? SubjectMatchResult.ok()
                    : SubjectMatchResult.fail("必须选考 " + String.join("、", groupSubjects));
        }
        return SubjectMatchResult.fail("专业组选科要求未配置或不受支持");
    }
}
