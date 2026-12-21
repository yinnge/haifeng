package com.haifeng.admin.service.impl.algorithm.config;

import com.haifeng.admin.dto.algorithm.config.ProvinceReformAddDTO;
import com.haifeng.common.entity.algorithm.ProvinceReform;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.ProvinceReformMapper;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProvinceReformServiceImplTest {

    private final ProvinceReformMapper mapper = mock(ProvinceReformMapper.class);
    private final ProvinceReformService reformLookup = mock(ProvinceReformService.class);
    private final ProvinceReformServiceImpl service = new ProvinceReformServiceImpl(mapper, reformLookup);

    {
        // Mockito 对 Long 返回值默认给 0L 而不是 null，这里显式声明"无已删除/无重复"
        when(mapper.selectDeletedIdByProvince(any())).thenReturn(null);
        when(mapper.selectIdByProvince(any())).thenReturn(null);
    }

    @Test
    void addDefaultsScoreSystemAndNormalizesPool() {
        ProvinceReformAddDTO dto = dto("浙江");
        dto.setSubjectPool(List.of("物理", " 技术 ", "化学", "物理"));

        service.add(dto);

        ArgumentCaptor<ProvinceReform> saved = ArgumentCaptor.forClass(ProvinceReform.class);
        verify(mapper).insert(saved.capture());
        assertThat(saved.getValue().getTotalScore()).isEqualTo((short) 750);
        assertThat(saved.getValue().getScoreStandardized()).isFalse();
        assertThat(saved.getValue().getSubjectPool()).containsExactly("物理", "技术", "化学");
        verify(reformLookup).evictCache();
    }

    @Test
    void rejectsUnknownSubjectOrTooSmallPool() {
        ProvinceReformAddDTO unknown = dto("浙江");
        unknown.setSubjectPool(List.of("物理", "化学", "信息"));
        assertThatThrownBy(() -> service.add(unknown))
                .isInstanceOf(BusinessException.class).hasMessageContaining("信息");

        ProvinceReformAddDTO small = dto("浙江");
        small.setSubjectPool(List.of("物理", "技术"));
        assertThatThrownBy(() -> service.add(small))
                .isInstanceOf(BusinessException.class).hasMessageContaining("至少需要3门");
        verify(mapper, never()).insert(any(ProvinceReform.class));
    }

    @Test
    void updateKeepsUnsentFieldsAndEmptyPoolResetsToDefault() {
        ProvinceReform existing = ProvinceReform.builder().id(1L).province("海南").reformYear((short) 2020)
                .reformModel("3+3").totalScore((short) 900).scoreStandardized(true)
                .subjectPool(List.of("物理", "化学", "生物", "技术")).build();
        when(mapper.selectByIdCustom(1L)).thenReturn(existing);

        ProvinceReformAddDTO keep = dto("海南");
        service.update(1L, keep);
        assertThat(existing.getTotalScore()).isEqualTo((short) 900);
        assertThat(existing.getScoreStandardized()).isTrue();
        assertThat(existing.getSubjectPool()).containsExactly("物理", "化学", "生物", "技术");

        ProvinceReformAddDTO reset = dto("海南");
        reset.setSubjectPool(List.of());
        service.update(1L, reset);
        assertThat(existing.getSubjectPool()).isNull();
    }

    private static ProvinceReformAddDTO dto(String province) {
        ProvinceReformAddDTO dto = new ProvinceReformAddDTO();
        dto.setProvince(province);
        dto.setReformYear((short) 2020);
        dto.setReformModel("3+3");
        return dto;
    }
}
