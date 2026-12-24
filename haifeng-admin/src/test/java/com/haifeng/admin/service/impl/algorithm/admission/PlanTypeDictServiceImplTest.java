package com.haifeng.admin.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictAddDTO;
import com.haifeng.common.entity.algorithm.PlanTypeDict;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.PlanTypeDictMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanTypeDictServiceImplTest {

    @Mock
    private PlanTypeDictMapper planTypeDictMapper;
    @Mock
    private AdmissionGroupMapper admissionGroupMapper;
    @InjectMocks
    private PlanTypeDictServiceImpl service;

    @BeforeAll
    static void initTableInfoCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, PlanTypeDict.class);
    }

    @Test
    void rejectsRenameWhenReferencedByActiveGroup() {
        when(planTypeDictMapper.selectById(1L)).thenReturn(
                PlanTypeDict.builder().id(1L).planType("普通").isActive(true).sortOrder(0).build());
        when(admissionGroupMapper.countActiveByPlanType("普通")).thenReturn(2L);
        PlanTypeDictAddDTO dto = new PlanTypeDictAddDTO();
        dto.setPlanType("普通组");
        dto.setSortOrder(0);
        dto.setIsActive(true);

        assertThatThrownBy(() -> service.update(1L, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("禁止修改");
        verify(planTypeDictMapper, never()).updateById(any(PlanTypeDict.class));
    }

    @Test
    void rejectsDisableWhenReferencedByActiveGroup() {
        when(planTypeDictMapper.selectById(1L)).thenReturn(
                PlanTypeDict.builder().id(1L).planType("国家专项").isActive(true).sortOrder(0).build());
        when(admissionGroupMapper.countActiveByPlanType("国家专项")).thenReturn(1L);

        assertThatThrownBy(() -> service.toggleActive(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("禁止停用");
        verify(planTypeDictMapper, never()).updateById(any(PlanTypeDict.class));
    }

    @Test
    void deletesUnreferencedValue() {
        when(planTypeDictMapper.selectById(1L)).thenReturn(
                PlanTypeDict.builder().id(1L).planType("预科班").isActive(true).sortOrder(0).build());
        when(admissionGroupMapper.countActiveByPlanType("预科班")).thenReturn(0L);

        service.delete(1L);

        verify(planTypeDictMapper).deleteById(1L);
    }

    @Test
    void rejectsDeleteWhenReferencedByActiveGroup() {
        when(planTypeDictMapper.selectById(1L)).thenReturn(
                PlanTypeDict.builder().id(1L).planType("预科班").isActive(true).sortOrder(0).build());
        when(admissionGroupMapper.countActiveByPlanType("预科班")).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("禁止删除");
        verify(planTypeDictMapper, never()).deleteById(1L);
    }
}
