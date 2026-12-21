package com.haifeng.app.service.impl.algorithm.admission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.response.ResultCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionConstraintFiltersTest {
    @Mock private ConstraintDictMapper mapper;
    @InjectMocks private AdmissionConstraintFilters filters;

    @Test
    void optionsUseTheGlobalOptionQueryAndOnlyExposePublicFields() throws Exception {
        when(mapper.selectActiveAdmissionOptions()).thenReturn(List.of(
                ConstraintDict.builder().code("COLOR").name("色盲不予录取").category("体检").severity("HARD")
                        .checkField("vision").checkOperator("EQ").checkValue("1").extraField("other").build()));

        List<AdmissionConstraintOptionVO> options = filters.options();

        ObjectMapper json = new ObjectMapper();
        assertThat(options).containsExactly(new AdmissionConstraintOptionVO("COLOR", "色盲不予录取", "体检", "HARD"));
        JsonNode serialized = json.valueToTree(options.get(0));
        assertThat(serialized).isEqualTo(json.readTree("""
                {"code":"COLOR","name":"色盲不予录取","category":"体检","severity":"HARD"}
                """));
    }

    @Test
    void resolvesAllDistinctCodesInOneBatchAndPreservesExactNames() {
        when(mapper.selectActiveBatchIds(List.of("COLOR", "UNUSED", "HEIGHT"))).thenReturn(List.of(
                entry("HEIGHT", "身高（女）≥160 cm"), entry("UNUSED", "暂未使用"), entry("COLOR", "色盲不予录取")));

        AdmissionConstraintFilters.Selection selection = filters.resolve(
                List.of("COLOR", "UNUSED", "COLOR"), List.of("HEIGHT"));

        assertThat(selection.includeNames()).containsExactly("色盲不予录取", "暂未使用");
        assertThat(selection.excludeNames()).containsExactly("身高（女）≥160 cm");
        verify(mapper).selectActiveBatchIds(List.of("COLOR", "UNUSED", "HEIGHT"));
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void skipsDictionaryLookupWhenNoFiltersAreSupplied() {
        AdmissionConstraintFilters.Selection selection = filters.resolve(null, List.of());

        assertThat(selection.includeNames()).isEmpty();
        assertThat(selection.excludeNames()).isEmpty();
        verifyNoInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNKNOWN", "INACTIVE", "DELETED"})
    void rejectsEveryCodeMissingFromTheActiveBatchRatherThanDroppingIt(String invalidCode) {
        when(mapper.selectActiveBatchIds(List.of("COLOR", invalidCode))).thenReturn(List.of(entry("COLOR", "色盲")));

        assertBadRequest(() -> filters.resolve(List.of("COLOR"), List.of(invalidCode)));
    }

    @Test
    void rejectsNullAndBlankCodesAndAnIncludeExcludeCodeOverlap() {
        assertBadRequest(() -> filters.resolve(Collections.singletonList(null), null));
        assertBadRequest(() -> filters.resolve(null, List.of(" ")));
        assertBadRequest(() -> filters.resolve(List.of("COLOR"), List.of("COLOR")));
        verifyNoInteractions(mapper);
    }

    @Test
    void detectsConflictsOnTheExactNameUsedBySqlAndDoesNotConflateSimilarLabels() {
        when(mapper.selectActiveBatchIds(List.of("COLOR", "ALIAS")))
                .thenReturn(List.of(entry("COLOR", "色盲"), entry("ALIAS", "色盲")));
        when(mapper.selectActiveBatchIds(List.of("COLOR", "MILD")))
                .thenReturn(List.of(entry("COLOR", "色盲"), entry("MILD", "轻度色盲")));

        assertBadRequest(() -> filters.resolve(List.of("COLOR"), List.of("ALIAS")));
        assertThat(filters.resolve(List.of("COLOR"), List.of("MILD")))
                .isEqualTo(new AdmissionConstraintFilters.Selection(List.of("色盲"), List.of("轻度色盲")));
    }

    private static void assertBadRequest(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.BAD_REQUEST.getCode()));
    }

    private static ConstraintDict entry(String code, String name) {
        return ConstraintDict.builder().code(code).name(name).build();
    }
}
