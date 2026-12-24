package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.haifeng.common.entity.algorithm.PlanTypeDict;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PlanTypeDictMapper extends BaseMapper<PlanTypeDict> {

    @Select("SELECT plan_type FROM t_plan_type_dict WHERE is_active = TRUE ORDER BY sort_order ASC, id ASC")
    List<String> selectActivePlanTypes();
}
