package com.haifeng.app.service.algorithm;

import com.haifeng.app.vo.algorithm.ConstraintDetailsVO;
import com.haifeng.app.vo.algorithm.ConstraintMatchVO;

import java.util.List;

/**
 * 约束服务接口
 */
public interface ConstraintService {

    /**
     * 获取当前用户触发的约束列表
     *
     * @return 约束匹配结果
     */
    ConstraintMatchVO matchConstraints();

    /**
     * 根据约束代码列表获取约束详情
     *
     * @param codes 约束代码列表
     * @return 约束详情列表
     */
    ConstraintDetailsVO getConstraintDetails(List<String> codes);
}
