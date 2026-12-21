package com.haifeng.common.mapper.algorithm;

import com.haifeng.common.entity.algorithm.AdmissionGroupConfig;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

/** 只读映射：年份和轮次始终从同一行读取。 */
@Mapper
public interface AdmissionGroupConfigMapper {

    @Select("""
            SELECT id, unified_year, evaluation_round, created_at, updated_at
            FROM t_admission_group_config
            WHERE id = 1
            """)
    @Results({
            @Result(column = "id", property = "id", id = true),
            @Result(column = "unified_year", property = "unifiedYear"),
            @Result(column = "evaluation_round", property = "evaluationRound"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt")
    })
    AdmissionGroupConfig selectSingleton();
}
