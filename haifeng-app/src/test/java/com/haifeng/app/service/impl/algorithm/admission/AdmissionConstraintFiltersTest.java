package com.haifeng.app.service.impl.algorithm.admission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
}
