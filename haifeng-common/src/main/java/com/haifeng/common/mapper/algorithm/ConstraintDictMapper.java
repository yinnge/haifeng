package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ConstraintDictMapper extends BaseMapper<ConstraintDict> {
    @Select("SELECT COUNT(*) FROM t_constraint_dict WHERE name = #{name} AND is_deleted = FALSE")
    int countByName(@Param("name") String name);

    @Select("SELECT COUNT(*) FROM t_constraint_dict WHERE name = #{name} AND code != #{excludeCode} AND is_deleted = FALSE")
    int countByNameExclude(@Param("name") String name, @Param("excludeCode") String excludeCode);

    @Select("SELECT code FROM t_constraint_dict WHERE name = #{name} AND is_deleted = FALSE")
    String selectCodeByName(@Param("name") String name);

    @Select("SELECT * FROM t_constraint_dict WHERE is_active = true AND is_deleted = FALSE ORDER BY sort_order ASC")
    List<ConstraintDict> selectActiveList();

    /** 全局招生报考限制选项：只提供仍被有效招生专业使用的字典项。 */
    @Select("""
            SELECT cd.code, cd.name, cd.category, cd.severity
            FROM t_constraint_dict cd
            WHERE cd.is_active = TRUE AND cd.is_deleted = FALSE
              AND EXISTS (
                  SELECT 1
                  FROM t_admission_major_score am
                  JOIN t_admission_group ag ON ag.id = am.group_id AND ag.is_deleted = FALSE
                  WHERE am.is_deleted = FALSE
                    AND am.constraints @> ARRAY[CAST(cd.name AS TEXT)]
              )
            ORDER BY cd.sort_order ASC, cd.code ASC
            """)
    List<ConstraintDict> selectActiveAdmissionOptions();

    @Select("SELECT name FROM t_constraint_dict WHERE is_active = true AND is_deleted = FALSE")
    List<String> selectActiveNames();

    @Select("<script>" +
            "SELECT * FROM t_constraint_dict " +
            "WHERE code IN " +
            "<foreach collection='codes' item='code' open='(' separator=',' close=')'>" +
            "#{code}" +
            "</foreach>" +
            " AND is_active = true AND is_deleted = FALSE" +
            "</script>")
    List<ConstraintDict> selectSeverityByCodes(@Param("codes") List<String> codes);

    @Select("SELECT * FROM t_constraint_dict WHERE code = #{code} AND is_deleted = TRUE")
    ConstraintDict selectDeletedByCode(@Param("code") String code);

    @Select("<script>" +
            "SELECT * FROM t_constraint_dict WHERE is_deleted = FALSE AND is_active = true AND code IN " +
            "<foreach collection='codes' item='code' open='(' separator=',' close=')'>" +
            "#{code}" +
            "</foreach>" +
            "</script>")
    List<ConstraintDict> selectActiveBatchIds(@Param("codes") List<String> codes);

    @Update("<script>" +
            "UPDATE t_constraint_dict SET is_deleted = TRUE WHERE code IN " +
            "<foreach collection='codes' item='code' open='(' separator=',' close=')'>" +
            "#{code}" +
            "</foreach>" +
            "</script>")
    int batchSoftDelete(@Param("codes") List<String> codes);

    /**
     * 物理删除（自定义SQL不被全局逻辑删除拦截器转换，可删除已禁用记录）。
     */
    @Delete("DELETE FROM t_constraint_dict WHERE code = #{code}")
    int physicalDeleteById(@Param("code") String code);

    @Delete("<script>DELETE FROM t_constraint_dict WHERE code IN " +
            "<foreach collection='codes' item='code' open='(' separator=',' close=')'>#{code}</foreach>" +
            "</script>")
    int physicalDeleteBatchIds(@Param("codes") List<String> codes);
}
