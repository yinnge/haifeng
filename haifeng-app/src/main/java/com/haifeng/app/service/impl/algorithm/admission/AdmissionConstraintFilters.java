package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.response.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 将 APP 的约束代码转换为招生明细 constraints 数组中保存的精确名称。 */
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

    Selection resolve(List<String> includeCodes, List<String> excludeCodes) {
        Set<String> includes = checkedCodes(includeCodes);
        Set<String> excludes = checkedCodes(excludeCodes);
        if (!Collections.disjoint(includes, excludes)) {
            throw conflictingSelection();
        }

        Set<String> requested = new LinkedHashSet<>(includes);
        requested.addAll(excludes);
        if (requested.isEmpty()) {
            return new Selection(List.of(), List.of());
        }

        // 选项列表只展示当前有数据的条目，但已启用、暂未使用的代码也是合法筛选条件。
        Map<String, String> namesByCode = constraintDictMapper.selectActiveBatchIds(List.copyOf(requested)).stream()
                .collect(Collectors.toMap(ConstraintDict::getCode, ConstraintDict::getName));
        if (!namesByCode.keySet().containsAll(requested)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "报考限制代码不存在或未启用");
        }

        List<String> includeNames = includes.stream().map(namesByCode::get).distinct().toList();
        List<String> excludeNames = excludes.stream().map(namesByCode::get).distinct().toList();
        if (!Collections.disjoint(includeNames, excludeNames)) {
            throw conflictingSelection();
        }
        return new Selection(includeNames, excludeNames);
    }

    private static Set<String> checkedCodes(List<String> codes) {
        if (codes == null) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "报考限制代码不能为空");
            }
            result.add(code);
        }
        return result;
    }

    private static BusinessException conflictingSelection() {
        return new BusinessException(ResultCode.BAD_REQUEST, "同一报考限制不能同时包含和排除");
    }

    record Selection(List<String> includeNames, List<String> excludeNames) {
    }
}
