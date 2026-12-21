package com.haifeng.common.service.algorithm;

import com.haifeng.common.entity.algorithm.ProvinceReform;
import com.haifeng.common.mapper.algorithm.ProvinceReformMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProvinceReformServiceTest {

    private final ProvinceReformMapper mapper = mock(ProvinceReformMapper.class);
    private final ProvinceReformService service = new ProvinceReformService(mapper);

    @Test
    void readsConfiguredScoreSystemAndSubjectPool() {
        when(mapper.selectList(any())).thenReturn(List.of(ProvinceReform.builder()
                .province("海南").reformYear((short) 2020).reformModel("3+3")
                .totalScore((short) 900).scoreStandardized(true)
                .subjectPool(List.of("物理", "化学", "生物", "政治", "历史", "地理", "技术")).build()));

        assertThat(service.getTotalScore("海南")).isEqualTo((short) 900);
        assertThat(service.isScoreStandardized("海南")).isTrue();
        assertThat(service.getSubjectPool("海南")).contains("技术").hasSize(7);
        // 三次读取只查一次库（进程内缓存）
        verify(mapper, times(1)).selectList(any());
    }

    @Test
    void fallsBackToNationalDefaultsWhenUnconfigured() {
        when(mapper.selectList(any())).thenReturn(List.of(ProvinceReform.builder()
                .province("山东").reformYear((short) 2020).reformModel("3+3").build()));

        assertThat(service.getTotalScore("山东")).isEqualTo(ProvinceReformService.DEFAULT_TOTAL_SCORE);
        assertThat(service.isScoreStandardized("山东")).isFalse();
        assertThat(service.getSubjectPool("山东")).isEqualTo(ProvinceReformService.DEFAULT_SUBJECT_POOL);
        assertThat(service.getTotalScore(null)).isEqualTo(ProvinceReformService.DEFAULT_TOTAL_SCORE);
    }

    @Test
    void evictCacheForcesReload() {
        when(mapper.selectList(any())).thenReturn(List.of());
        service.getTotalScore("上海");
        service.evictCache();
        service.getTotalScore("上海");
        verify(mapper, times(2)).selectList(any());
    }
}
