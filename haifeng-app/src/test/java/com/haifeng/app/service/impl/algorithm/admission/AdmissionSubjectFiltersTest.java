package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.matcher.SubjectMatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdmissionSubjectFiltersTest {
    /** 未打桩的 mock 返回空科目池 → 回退默认六科；浙江单独打桩七选三 */
    private final ProvinceReformService reform = mock(ProvinceReformService.class);
    private final AdmissionSubjectFilters filters = new AdmissionSubjectFilters(new SubjectMatcher(), reform);

    @Test
    void zhejiangThreePlusThreeOffersTechnologyAsRequiredSubject() {
        when(reform.getSubjectPool("浙江")).thenReturn(List.of("物理", "化学", "生物", "政治", "历史", "地理", "技术"));
        MemberGaokao zhejiang = archive("3+3", "物理", "化学", "技术");
        zhejiang.setGaokaoProvince("浙江");

        var profile = filters.resolve(zhejiang);

        assertThat(profile.toOptions().requiredSubjects()).containsExactly("物理", "化学", "技术");
        assertThat(profile.comparableSubjects()).contains("技术");
        assertThat(profile.validateRequiredSubjects(List.of("技术"), false)).containsExactly("技术");
    }

    @Test
    void technologyIsDroppedOutsideZhejiang() {
        MemberGaokao shandong = archive("3+3", "物理", "化学", "技术");
        shandong.setGaokaoProvince("山东");

        var profile = filters.resolve(shandong);

        assertThat(profile.toOptions().requiredSubjects()).containsExactly("物理", "化学");
        assertBadRequest(() -> profile.validateRequiredSubjects(List.of("技术"), false), "高考档案");
    }

    @ParameterizedTest
    @CsvSource({"物理,物理类", "历史,历史类"})
    void threePlusOnePlusTwoOffersOnlyActualReselections(String first, String category) {
        var profile = filters.resolve(archive("3+1+2", first, "化学", "地理"));

        assertThat(profile.toOptions().subjectCategory()).isEqualTo(category);
        assertThat(profile.toOptions().unrestrictedSubjectsAvailable()).isTrue();
        assertThat(profile.toOptions().requiredSubjects()).containsExactly("化学", "地理");
        assertThat(profile.comparableSubjects()).containsExactly(first, "化学", "地理");
        assertThat(profile.validateRequiredSubjects(List.of("化学", "地理"), false)).containsExactly("化学", "地理");
        assertBadRequest(() -> profile.validateRequiredSubjects(List.of(first), false), "高考档案");
        assertBadRequest(() -> profile.validateRequiredSubjects(List.of("化学"), true), "同时筛选");
    }

    @Test
    void threePlusThreeOffersKnownSubjectsWithoutInventingMissingOnes() {
        var profile = filters.resolve(archive("3+3", null, "历史", "政治"));

        assertThat(profile.toOptions().subjectCategory()).isEqualTo("不分文理");
        assertThat(profile.toOptions().requiredSubjects()).containsExactly("历史", "政治");
        assertThat(profile.comparableSubjects()).containsExactly("历史", "政治");
        assertBadRequest(() -> profile.validateRequiredSubjects(List.of("地理"), false), "高考档案");
    }

    @Test
    void threePlusThreeOffersAllThreeSubjectsWhenFilled() {
        var profile = filters.resolve(archive("3+3", "物理", "化学", "地理"));
        assertThat(profile.toOptions().requiredSubjects()).containsExactly("物理", "化学", "地理");
    }

    @ParameterizedTest
    @CsvSource({"文科,历史,政治,地理", "理科,物理,化学,生物"})
    void traditionalKeepsComparableSubjectsButOnlyOffersUnrestricted(String category, String first,
                                                                        String second, String third) {
        var profile = filters.resolve(archive("传统文理", category, null, null));

        assertThat(profile.toOptions().subjectCategory()).isEqualTo(category);
        assertThat(profile.toOptions().requiredSubjects()).isEmpty();
        assertThat(profile.comparableSubjects()).containsExactly(first, second, third, category);
        assertThat(profile.validateRequiredSubjects(null, true)).isEmpty();
        assertBadRequest(() -> profile.validateRequiredSubjects(List.of(second), false), "高考档案");
    }

    @Test
    void missingCategoryRequiresProfileInsteadOfRemovingCategoryFilter() {
        assertBadRequest(() -> filters.resolve(archive("3+1+2", null, "化学", "地理")), "补全高考档案");
        assertBadRequest(() -> filters.resolve(archive("传统文理", "化学", null, null)), "补全高考档案");
        assertBadRequest(() -> filters.resolve(archive(null, "物理", "化学", "地理")), "补全高考档案");
    }

    private static MemberGaokao archive(String model, String first, String second, String third) {
        return MemberGaokao.builder().reformModel(model).subjectType(first)
                .secondSubjectType(second).thirdSubjectType(third).build();
    }

    private static void assertBadRequest(Runnable operation, String message) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getCode()).isEqualTo(ResultCode.BAD_REQUEST.getCode());
            assertThat(exception.getMsg()).contains(message);
        });
    }
}
