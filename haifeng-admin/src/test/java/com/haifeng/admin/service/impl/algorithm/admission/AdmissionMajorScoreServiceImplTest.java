package com.haifeng.admin.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.admission.AdmissionMajorScoreAddDTO;
import com.haifeng.admin.dto.algorithm.admission.AdmissionMajorScoreQueryDTO;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdmissionMajorScoreServiceImplTest {

    @Mock
    private AdmissionMajorScoreMapper admissionMajorScoreMapper;

    @Mock
    private AdmissionGroupMapper admissionGroupMapper;

    @Mock
    private ConstraintDictMapper constraintDictMapper;

    @InjectMocks
    private AdmissionMajorScoreServiceImpl admissionMajorScoreService;

    @Captor
    private ArgumentCaptor<AdmissionMajorScore> entityCaptor;

    @Test
    void addRejectsConstraintNameNotInActiveDict() {
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setConstraints(List.of("不存在的限制"));
        when(admissionGroupMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        when(admissionMajorScoreMapper.countByGroupIdAndMajorCode(10, "080901", null)).thenReturn(0);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of("色盲不可报考"));

        assertThatThrownBy(() -> admissionMajorScoreService.add(dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在的限制")
                .extracting("code")
                .isEqualTo(400);
        verify(admissionMajorScoreMapper, never()).insert(any(AdmissionMajorScore.class));
    }

    @Test
    void addStoresTrimmedConstraintNameWhenItExistsInActiveDict() {
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setConstraints(List.of(" 色盲不可报考 "));
        when(admissionGroupMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        when(admissionMajorScoreMapper.countByGroupIdAndMajorCode(10, "080901", null)).thenReturn(0);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of("色盲不可报考"));

        admissionMajorScoreService.add(dto);

        verify(admissionMajorScoreMapper).insert(entityCaptor.capture());
        assertThat(entityCaptor.getValue().getConstraints()).containsExactly("色盲不可报考");
    }

    @Test
    void updateRejectsConstraintNameNotInActiveDict() {
        AdmissionMajorScore existing = AdmissionMajorScore.builder()
                .id(5)
                .groupId(10)
                .majorCode("080901")
                .majorName("计算机科学与技术")
                .build();
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setConstraints(List.of("不存在的限制"));
        when(admissionMajorScoreMapper.selectByIdCustom(5)).thenReturn(existing);
        when(admissionGroupMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        when(admissionMajorScoreMapper.countByGroupIdAndMajorCode(10, "080901", 5)).thenReturn(0);
        lenient().when(constraintDictMapper.selectActiveNames()).thenReturn(List.of("色盲不可报考"));

        assertThatThrownBy(() -> admissionMajorScoreService.update(5, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在的限制")
                .extracting("code")
                .isEqualTo(400);
        verify(admissionMajorScoreMapper, never()).updateByIdCustom(any(AdmissionMajorScore.class));
    }

    @Test
    void addStoresFreeTuitionAndDetailReturnsIt() {
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setTuition(0);
        when(admissionGroupMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        admissionMajorScoreService.add(dto);

        verify(admissionMajorScoreMapper).insert(entityCaptor.capture());
        AdmissionMajorScore stored = entityCaptor.getValue();
        assertThat(stored.getTuition()).isZero();
        when(admissionMajorScoreMapper.selectByIdCustom(5)).thenReturn(stored);
        assertThat(admissionMajorScoreService.detail(5).getTuition()).isZero();
    }

    @Test
    void addAndUpdateRejectNegativeTuitionFromNonHttpCallers() {
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setTuition(-1);

        assertThatThrownBy(() -> admissionMajorScoreService.add(dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("学费");
        assertThatThrownBy(() -> admissionMajorScoreService.update(5, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("学费");

        verify(admissionMajorScoreMapper, never()).insert(any(AdmissionMajorScore.class));
        verify(admissionMajorScoreMapper, never()).updateByIdCustom(any(AdmissionMajorScore.class));
    }

    @ParameterizedTest
    @CsvSource({"5500, , 5500", "5500, 0, 0", "0, , 0"})
    void updateKeepsTuitionWhenNullAndAcceptsExplicitZero(int stored, Integer incoming, int result) {
        AdmissionMajorScore existing = AdmissionMajorScore.builder().id(5).tuition(stored).build();
        when(admissionMajorScoreMapper.selectByIdCustom(5)).thenReturn(existing);
        when(admissionGroupMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        when(admissionMajorScoreMapper.updateByIdCustom(any(AdmissionMajorScore.class))).thenReturn(1);
        AdmissionMajorScoreAddDTO dto = addDTO();
        dto.setTuition(incoming);

        admissionMajorScoreService.update(5, dto);

        verify(admissionMajorScoreMapper).updateByIdCustom(entityCaptor.capture());
        assertThat(entityCaptor.getValue().getTuition()).isEqualTo(result);
    }

    @Test
    @SuppressWarnings("unchecked")
    void pagePassesTrimmedUniversityNameToMapperParams() {
        AdmissionMajorScoreQueryDTO dto = new AdmissionMajorScoreQueryDTO();
        dto.setUniversityName("  清华大学  ");
        when(admissionMajorScoreMapper.selectPageCustom(any(Page.class), anyMap()))
                .thenReturn(new Page<>(1, 10));

        admissionMajorScoreService.page(dto);

        ArgumentCaptor<Map> captor = ArgumentCaptor.forClass(Map.class);
        verify(admissionMajorScoreMapper).selectPageCustom(any(Page.class), captor.capture());
        assertThat(captor.getValue()).containsEntry("universityName", "清华大学");
    }

    private AdmissionMajorScoreAddDTO addDTO() {
        AdmissionMajorScoreAddDTO dto = new AdmissionMajorScoreAddDTO();
        dto.setGroupId(10);
        dto.setYear(2025);
        dto.setMajorCode("080901");
        dto.setMajorName("计算机科学与技术");
        return dto;
    }
}
