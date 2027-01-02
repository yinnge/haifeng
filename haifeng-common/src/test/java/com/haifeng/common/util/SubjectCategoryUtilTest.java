package com.haifeng.common.util;

import com.haifeng.common.entity.algorithm.MemberGaokao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SubjectCategoryUtilTest {

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "传统文理, 文科, 文科",
            "传统文理, 理科, 理科",
            "3+1+2, 物理, 物理类",
            "3+1+2, 历史, 历史类",
            "3+3, 化学, 不分文理",
            "3+3, 物理, 不分文理",
            "3+3, NULL, 不分文理",
            // 已是科类口径的值原样返回（兼容前端直接传科类）
            "3+1+2, 物理类, 物理类",
            // 改革模式缺失时按首选科目推断
            "NULL, 物理, 物理类",
            "NULL, 文科, 文科",
            "NULL, 地理, 不分文理",
            "3+1+2, NULL, NULL",
            "3+1+2, 化学, NULL"
    })
    void resolvesCategoryFromReformModelAndFirstSubject(String reformModel, String firstSubject, String expected) {
        assertThat(SubjectCategoryUtil.resolve(reformModel, firstSubject)).isEqualTo(expected);
    }

    @Test
    void resolvesFromArchive() {
        MemberGaokao archive = MemberGaokao.builder().reformModel("3+1+2").subjectType(" 历史 ").build();
        assertThat(SubjectCategoryUtil.resolve(archive)).isEqualTo("历史类");
        assertThat(SubjectCategoryUtil.resolve((MemberGaokao) null)).isNull();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "3+1+2, 理科, 物理类",
            "3+1+2, 物理类, 物理类",
            "3+1+2, 文科, 历史类",
            "3+1+2, 历史类, 历史类",
            "3+1+2, 不分文理, 不分文理",
            "3+3, 文科, 不分文理",
            "3+3, 理科, 不分文理",
            "3+3, 物理类, 不分文理",
            "3+3, 历史类, 不分文理",
            "3+3, 不分文理, 不分文理",
            "传统文理, 物理类, 理科",
            "传统文理, 理科, 理科",
            "传统文理, 历史类, 文科",
            "传统文理, 文科, 文科",
            "传统文理, 不分文理, 不分文理",
            "NULL, 物理类, 理科",
            "NULL, 历史类, 文科",
            "3+1+2, NULL, NULL"
    })
    void normalizesCategoryToReformModel(String reformModel, String category, String expected) {
        assertThat(SubjectCategoryUtil.normalizeToReformModel(category, reformModel)).isEqualTo(expected);
    }

    @Test
    void allowedCategoriesFollowReformModel() {
        assertThat(SubjectCategoryUtil.allowedFor("3+1+2")).containsExactlyInAnyOrder("物理类", "历史类", "不分文理");
        assertThat(SubjectCategoryUtil.allowedFor("传统文理")).containsExactlyInAnyOrder("文科", "理科", "不分文理");
        assertThat(SubjectCategoryUtil.allowedFor("3+3")).containsExactly("不分文理");
        assertThat(SubjectCategoryUtil.allowedFor(null)).containsExactlyInAnyOrder("文科", "理科", "不分文理");
    }

    @Test
    void visibleGroupsAreOwnTrackPlusUnified() {
        assertThat(SubjectCategoryUtil.visibleGroupCategories("物理类")).containsExactly("物理类", "不分文理");
        assertThat(SubjectCategoryUtil.visibleGroupCategories("不分文理")).containsExactly("不分文理");
        assertThat(SubjectCategoryUtil.visibleGroupCategories(null)).isNull();

        assertThat(SubjectCategoryUtil.isVisible("物理类", "物理类")).isTrue();
        assertThat(SubjectCategoryUtil.isVisible("不分文理", "历史类")).isTrue();
        assertThat(SubjectCategoryUtil.isVisible("历史类", "物理类")).isFalse();
        assertThat(SubjectCategoryUtil.isVisible("文科", "理科")).isFalse();
        // 任一侧缺失不拦截
        assertThat(SubjectCategoryUtil.isVisible(null, "物理类")).isTrue();
        assertThat(SubjectCategoryUtil.isVisible("历史类", null)).isTrue();
    }
}
