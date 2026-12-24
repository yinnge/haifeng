package com.haifeng.common.mapper.algorithm.wish;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.haifeng.common.entity.algorithm.wish.WishPlan;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface WishPlanMapper extends BaseMapper<WishPlan> {

    /**
     * 物理删除志愿方案（绕过 @TableLogic 逻辑删除）。
     * 教师删除学生 / 重新填报时需「物理清空数据」，不走 is_deleted 标记。
     */
    @Delete("DELETE FROM t_wish_plan WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Integer id);
}
