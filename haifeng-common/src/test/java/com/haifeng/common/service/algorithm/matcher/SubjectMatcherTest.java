package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SubjectMatcherTest {

    private final SubjectMatcher matcher = new SubjectMatcher();

    @Test
    void matchesTraditionalScienceForBothNewExamModelsRegardlessOfSubjectOrder() {
        AdmissionGroup science = group("不限", "理科");
        assertThat(matcher.match(archive("3+1+2", "物理", "化学", "生物"), science).isMatch()).isTrue();
        assertThat(matcher.match(archive("3+3", "化学", "生物", "物理"), science).isMatch()).isTrue();
        assertThat(matcher.match(archive("3+1+2", "物理", "化学", "地理"), science).isMatch()).isFalse();
        assertThat(matcher.match(archive("3+1+2", "物理", "化学", null), science).isMatch()).isFalse();
    }

    @Test
    void matchesTraditionalArtsWithoutMatchingScience() {
        MemberGaokao arts = archive("3+1+2", "历史", "政治", "地理");
        assertThat(matcher.match(arts, group("必选1", "文科")).isMatch()).isTrue();
        assertThat(matcher.match(arts, group("不限", "理科")).isMatch()).isFalse();
    }

    @Test
    void comparesExplicitRequirementsAgainstTheActualOrTraditionalSubjects() {
        AdmissionGroup physicsAndChemistry = group("必选2", "物理", "化学");
        assertThat(matcher.match(archive("3+3", "物理", "化学", "地理"), physicsAndChemistry).isMatch()).isTrue();
        assertThat(matcher.match(archive(null, "理科", null, null), physicsAndChemistry).isMatch()).isTrue();
        assertThat(matcher.match(archive(null, "文科", null, null), physicsAndChemistry).isMatch()).isFalse();
        assertThat(matcher.match(archive(null, "文科", null, null), group("2选1", "物理", "政治")).isMatch()).isTrue();
    }

    private static AdmissionGroup group(String requirementType, String... subjects) {
        return AdmissionGroup.builder().requirementType(requirementType).subjects(List.of(subjects)).build();
    }

    private static MemberGaokao archive(String reformModel, String first, String second, String third) {
        return MemberGaokao.builder().reformModel(reformModel).subjectType(first)
                .secondSubjectType(second).thirdSubjectType(third).build();
    }
}
