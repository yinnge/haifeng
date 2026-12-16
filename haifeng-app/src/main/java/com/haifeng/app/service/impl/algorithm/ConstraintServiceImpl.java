package com.haifeng.app.service.impl.algorithm;

import com.haifeng.app.service.algorithm.ConstraintService;
import com.haifeng.app.vo.algorithm.*;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.service.algorithm.matcher.ConstraintMatcherService;
import com.haifeng.common.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 约束服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConstraintServiceImpl implements ConstraintService {

    private final ConstraintDictMapper constraintDictMapper;
    private final ConstraintMatcherService constraintMatcherService;

    @Override
    public ConstraintMatchVO matchConstraints() {
        Long memberId = SecurityUtil.getCurrentMemberId();
        List<String> triggeredCodes = constraintMatcherService.matchConstraints(memberId);
        return ConstraintMatchVO.builder()
                .constraintCodes(triggeredCodes)
                .build();
    }

    @Override
    public ConstraintDetailsVO getConstraintDetails(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return ConstraintDetailsVO.builder()
                    .constraints(Collections.emptyList())
                    .build();
        }

        // 批量查询约束详情（仅未删除的）
        List<ConstraintDict> constraints = constraintDictMapper.selectActiveBatchIds(codes);

        List<ConstraintDetailVO> details = constraints.stream()
                .map(this::toDetailVO)
                .collect(Collectors.toList());

        return ConstraintDetailsVO.builder()
                .constraints(details)
                .build();
    }

    /**
     * 转换为详情VO
     */
    private ConstraintDetailVO toDetailVO(ConstraintDict dict) {
        return ConstraintDetailVO.builder()
                .code(dict.getCode())
                .name(dict.getName())
                .category(dict.getCategory())
                .description(dict.getDescription())
                .severity(dict.getSeverity())
                .build();
    }
}
