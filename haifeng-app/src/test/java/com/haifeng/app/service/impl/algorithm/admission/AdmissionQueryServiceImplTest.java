package com.haifeng.app.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.service.algorithm.matcher.ConstraintMatcherService;
import com.haifeng.common.service.algorithm.matcher.SubjectMatcher;
import com.haifeng.common.service.algorithm.safety.SafetyLevelService;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionQueryServiceImplTest {

    @Mock private GuestArchiveResolver archiveResolver;
    @Mock private AdmissionGroupMapper groupMapper;
    @Mock private AdmissionMajorScoreMapper majorMapper;
    @Mock private UniversityMapper universityMapper;
    @Mock private SafetyLevelService safetyService;
    @Mock private ConstraintMatcherService constraintMatcher;

    private AdmissionQueryServiceImpl service;
    private AdmissionGroupQueryDTO dto;

    @BeforeEach
    void setUp() {
        service = new AdmissionQueryServiceImpl(archiveResolver, groupMapper, majorMapper,
                universityMapper, new SubjectMatcher(), safetyService, constraintMatcher, new ObjectMapper());
        dto = new AdmissionGroupQueryDTO();
        dto.setBatch("本科批");
        dto.setSubjectFilter(true);
        dto.setPage(1);
        dto.setSize(10);
        when(archiveResolver.resolve(dto)).thenReturn(MemberGaokao.builder().gaokaoProvince("山西")
                .gaokaoYear((short) 2026).score(534).subjectType("物理")
                .secondSubjectType("化学").thirdSubjectType("生物").build());
    }

    @Test
    void returnsCurrentAndHistoricalCatalogRowsInTheSamePage() {
        when(groupMapper.selectPageByCondition("山西", "本科批", (short) 2022, (short) 2026, true,
                "{物理,化学,生物,理科}", null, null, null, null, "%本科批%", 10, 0))
                .thenReturn(List.of(group(1, 2026), group(2, 2025), group(3, 2024)));
        when(groupMapper.countByCondition("山西", "本科批", (short) 2022, (short) 2026, true,
                "{物理,化学,生物,理科}", null, null, null, null, "%本科批%")).thenReturn(3L);

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(3);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getSourceYear)
                .containsExactly((short) 2026, (short) 2025, (short) 2024);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getHistoricalReference)
                .containsExactly(false, true, true);
        assertThat(result.getRecords()).allMatch(AdmissionGroupPageVO::getSubjectMatch);
    }

    @Test
    void searchesTheSameFiveYearsBeforeApplyingSafetyFilter() {
        dto.setMinSafetyLevel(new BigDecimal("0.40"));
        when(groupMapper.selectAllByCondition("山西", "本科批", (short) 2022, (short) 2026, true,
                "{物理,化学,生物,理科}", null, null, null, null, "%本科批%"))
                .thenReturn(List.of(group(2, 2025), group(3, 2024)));
        when(majorMapper.selectList(any())).thenReturn(List.of(
                AdmissionMajorScore.builder().groupId(2).build(), AdmissionMajorScore.builder().groupId(3).build()));
        when(safetyService.calculateMajorSafety(any(), any(), any(), any(), any(), any()))
                .thenReturn(SafetyCalcResult.builder().safetyLevel(new BigDecimal("0.50")).build());

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getSourceYear)
                .containsExactly((short) 2025, (short) 2024);
    }

    @Test
    void fillsUniversityImageUrlForCurrentPage() {
        AdmissionGroup group = AdmissionGroup.builder().id(1).year((short) 2026).province("山西")
                .universityId(100L).subjects(List.of("理科")).requirementType("不限").build();
        when(groupMapper.selectPageByCondition("山西", "本科批", (short) 2022, (short) 2026, true,
                "{物理,化学,生物,理科}", null, null, null, null, "%本科批%", 10, 0))
                .thenReturn(List.of(group));
        when(groupMapper.countByCondition("山西", "本科批", (short) 2022, (short) 2026, true,
                "{物理,化学,生物,理科}", null, null, null, null, "%本科批%")).thenReturn(1L);
        when(universityMapper.selectList(any())).thenReturn(List.of(
                University.builder().id(100L).imageUrl("https://cdn.example/logo.png").build()));

        IPage<AdmissionGroupPageVO> result = service.pageGroups(dto);

        assertThat(result.getRecords()).extracting(AdmissionGroupPageVO::getUniversityImageUrl)
                .containsExactly("https://cdn.example/logo.png");
    }

    private static AdmissionGroup group(int id, int year) {
        return AdmissionGroup.builder().id(id).year((short) year).province("山西")
                .subjects(List.of("理科")).requirementType("不限").build();
    }
}
