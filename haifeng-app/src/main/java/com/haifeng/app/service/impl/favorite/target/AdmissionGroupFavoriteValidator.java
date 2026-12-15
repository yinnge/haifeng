package com.haifeng.app.service.impl.favorite.target;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.app.service.favorite.FavoriteTargetValidator;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.enums.FavoriteTargetType;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 专业组收藏目标校验：按自增 id 查存在。
 * 走 MP 内置 selectCount，全局逻辑删除拦截器自动附加 is_deleted=false，
 * 已下架/删除的组不再视为有效收藏目标，添加收藏时会被拒绝。
 */
@Component
@RequiredArgsConstructor
public class AdmissionGroupFavoriteValidator implements FavoriteTargetValidator {

    private final AdmissionGroupMapper admissionGroupMapper;

    @Override
    public FavoriteTargetType type() {
        return FavoriteTargetType.ADMISSION_GROUP;
    }

    @Override
    public boolean exists(Long targetId) {
        Long count = admissionGroupMapper.selectCount(new LambdaQueryWrapper<AdmissionGroup>()
                .eq(AdmissionGroup::getId, targetId.intValue()));
        return count != null && count > 0;
    }
}
