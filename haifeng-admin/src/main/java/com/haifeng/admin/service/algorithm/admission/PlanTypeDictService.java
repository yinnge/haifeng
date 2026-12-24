package com.haifeng.admin.service.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictAddDTO;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictQueryDTO;
import com.haifeng.admin.vo.algorithm.admission.PlanTypeDictListVO;

import java.util.List;

public interface PlanTypeDictService {
    IPage<PlanTypeDictListVO> page(PlanTypeDictQueryDTO dto);
    PlanTypeDictListVO detail(Long id);
    List<PlanTypeDictListVO> options();
    void add(PlanTypeDictAddDTO dto);
    void update(Long id, PlanTypeDictAddDTO dto);
    void toggleActive(Long id);
    void delete(Long id);
}
