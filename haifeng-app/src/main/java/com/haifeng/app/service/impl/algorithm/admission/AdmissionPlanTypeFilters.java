package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.PlanTypeDictMapper;
import com.haifeng.common.response.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 招生类型筛选：选项来自字典，仅接受启用中的字典值；多选内部 OR。 */
@Component
@RequiredArgsConstructor
class AdmissionPlanTypeFilters {

    private final PlanTypeDictMapper planTypeDictMapper;

    List<String> options() {
        return planTypeDictMapper.selectActivePlanTypes();
    }

    List<String> resolve(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return List.of();
        }
        Set<String> values = new LinkedHashSet<>();
        for (String value : requested) {
            if (value == null || value.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "招生类型不能为空");
            }
            values.add(value.trim());
        }
        Set<String> active = new HashSet<>(planTypeDictMapper.selectActivePlanTypes());
        if (!active.containsAll(values)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "招生类型不存在或未启用");
        }
        return List.copyOf(values);
    }
}
