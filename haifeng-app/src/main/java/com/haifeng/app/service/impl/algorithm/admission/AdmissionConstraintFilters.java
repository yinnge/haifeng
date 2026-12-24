package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** 报考限制字典选项。约束筛选不在 APP 查询面板暴露，约束匹配由档案自动完成。 */
@Component
@RequiredArgsConstructor
class AdmissionConstraintFilters {

    private final ConstraintDictMapper constraintDictMapper;

    List<AdmissionConstraintOptionVO> options() {
        return constraintDictMapper.selectActiveAdmissionOptions().stream()
                .map(dict -> new AdmissionConstraintOptionVO(
                        dict.getCode(), dict.getName(), dict.getCategory(), dict.getSeverity()))
                .toList();
    }
}
