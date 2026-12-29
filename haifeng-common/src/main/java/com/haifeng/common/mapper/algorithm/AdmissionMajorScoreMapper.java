package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.config.JsonbTypeHandler;
import com.haifeng.common.config.StringListTypeHandler;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface AdmissionMajorScoreMapper extends BaseMapper<AdmissionMajorScore> {

    @Update("UPDATE t_admission_major_score SET is_deleted = #{isDeleted} WHERE id = #{id}")
    int updateIsDeletedById(@Param("id") Integer id, @Param("isDeleted") Boolean isDeleted);

    @Delete("DELETE FROM t_admission_major_score WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Integer id);

    @Delete("<script>DELETE FROM t_admission_major_score WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    int physicalDeleteBatchIds(@Param("ids") List<Integer> ids);

    /**
     * 自定义全量更新（绕过 MP 全局逻辑删除过滤器）。
     */
    @Update("UPDATE t_admission_major_score SET " +
            "group_id = #{groupId}, major_id = #{majorId}, " +
            "major_code = #{majorCode}, major_name = #{majorName}, " +
            "education_level = #{educationLevel}, duration = #{duration}, " +
            "tuition = #{tuition}, description = #{description}, " +
            "subjects = #{subjects,typeHandler=com.haifeng.common.config.StringListTypeHandler}, " +
            "requirement_type = #{requirementType}, " +
            "history = #{history,typeHandler=com.haifeng.common.config.JsonbTypeHandler}, " +
            "constraints = #{constraints,typeHandler=com.haifeng.common.config.StringListTypeHandler}, " +
            "updated_at = NOW() " +
            "WHERE id = #{id}")
    int updateByIdCustom(AdmissionMajorScore entity);

    @Select("<script>" +
            "SELECT COUNT(*) FROM t_admission_major_score " +
            "WHERE group_id = #{groupId} AND major_code = #{majorCode} " +
            "AND is_deleted = FALSE " +
            "<if test='excludeId != null'>" +
            "AND id != #{excludeId}" +
            "</if>" +
            "</script>")
    int countByGroupIdAndMajorCode(
            @Param("groupId") Integer groupId,
            @Param("majorCode") String majorCode,
            @Param("excludeId") Integer excludeId);

    /**
     * 分页查询（含已禁用）。
     * <p>
     * 关键词类条件（专业代码 / 专业名称 / 所属大学名称）互为 OR，与精确筛选条件为 AND 关系。
     */
    @Select("<script>" +
            "SELECT s.*, g.university_name AS university_name " +
            "FROM t_admission_major_score s " +
            "LEFT JOIN t_admission_group g ON s.group_id = g.id AND g.is_deleted = FALSE " +
            "<where>" +
            "<if test='params.isDeleted != null'>AND s.is_deleted = #{params.isDeleted} </if>" +
            "<if test='params.groupId != null'>AND s.group_id = #{params.groupId} </if>" +
            "<if test='params.educationLevel != null and params.educationLevel != \"\"'>AND s.education_level = #{params.educationLevel} </if>" +
            "<if test='params.requirementType != null and params.requirementType != \"\"'>AND s.requirement_type = #{params.requirementType} </if>" +
            "<if test='(params.majorCode != null and params.majorCode != \"\") or (params.majorName != null and params.majorName != \"\") or (params.universityName != null and params.universityName != \"\")'>" +
            "AND (" +
            "<if test='params.majorCode != null and params.majorCode != \"\"'>s.major_code LIKE CONCAT('%', #{params.majorCode}, '%') OR </if>" +
            "<if test='params.majorName != null and params.majorName != \"\"'>s.major_name LIKE CONCAT('%', #{params.majorName}, '%') OR </if>" +
            "<if test='params.universityName != null and params.universityName != \"\"'>g.university_name LIKE CONCAT('%', #{params.universityName}, '%') OR </if>" +
            "1 = 0" +
            ")" +
            "</if>" +
            "</where>" +
            "ORDER BY s.major_code ASC, s.id ASC" +
            "</script>")
    @Results({
            @Result(column = "constraints", property = "constraints", typeHandler = StringListTypeHandler.class),
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class),
            @Result(column = "university_name", property = "universityName")
    })
    IPage<AdmissionMajorScore> selectPageCustom(Page<?> page, @Param("params") Map<String, Object> params);

    @Select("SELECT * FROM t_admission_major_score WHERE id = #{id}")
    @Results({
            @Result(column = "constraints", property = "constraints", typeHandler = StringListTypeHandler.class),
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    AdmissionMajorScore selectByIdCustom(@Param("id") Integer id);

    /**
     * 向 history jsonb 数组追加一条记录（不覆盖已有年份）
     */
    @Update("<script>" +
            "UPDATE t_admission_major_score SET " +
            "history = CASE " +
            "  WHEN history IS NULL OR history = '[]'::jsonb THEN " +
            "    #{newEntry,typeHandler=com.haifeng.common.config.JsonbTypeHandler} " +
            "  WHEN EXISTS (SELECT 1 FROM jsonb_array_elements(history) e WHERE (e->>'year')::int = #{year}) THEN " +
            "    history " +
            "  ELSE " +
            "    history || #{newEntry,typeHandler=com.haifeng.common.config.JsonbTypeHandler} " +
            "END, " +
            "updated_at = NOW() " +
            "WHERE id = #{id}" +
            "</script>")
    int appendHistory(@Param("id") Integer id,
                      @Param("year") Integer year,
                      @Param("newEntry") Object newEntry);

    /**
     * 锁定当前明细后，仅补齐指定年份第一条历史记录中缺失或为 JSON null 的计划人数。
     * 返回 0 表示该记录已变化或已有计划人数，由导入事务按冲突处理。
     */
    @Update("""
            WITH locked AS (
                SELECT id, history
                FROM t_admission_major_score
                WHERE id = #{id} AND group_id = #{groupId} AND major_code = #{majorCode}
                  AND is_deleted = FALSE
                FOR NO KEY UPDATE
            )
            UPDATE t_admission_major_score AS score
            SET history = jsonb_set(locked.history,
                    ARRAY[CAST(target.position - 1 AS text), 'enrollmentCount'],
                    to_jsonb(CAST(#{enrollmentCount} AS integer))),
                updated_at = NOW()
            FROM locked
            CROSS JOIN LATERAL (
                SELECT h.entry, h.position
                FROM jsonb_array_elements(
                    CASE WHEN jsonb_typeof(locked.history) = 'array' THEN locked.history ELSE '[]'::jsonb END
                ) WITH ORDINALITY AS h(entry, position)
                WHERE CASE WHEN btrim(h.entry ->> 'year') ~ '^[+-]?[0-9]+$'
                                AND pg_input_is_valid(h.entry ->> 'year', 'integer')
                           THEN CAST(h.entry ->> 'year' AS integer) = #{year} ELSE FALSE END
                ORDER BY h.position
                LIMIT 1
            ) AS target
            WHERE score.id = locked.id
              AND COALESCE(target.entry -> 'enrollmentCount', 'null'::jsonb) = 'null'::jsonb
            """)
    int fillMissingEnrollmentCount(@Param("id") Integer id,
                                   @Param("groupId") Integer groupId,
                                   @Param("majorCode") String majorCode,
                                   @Param("year") Integer year,
                                   @Param("enrollmentCount") Integer enrollmentCount);

    /**
     * 设置 history jsonb（全量覆盖）
     */
    @Update("UPDATE t_admission_major_score SET history = #{history,typeHandler=com.haifeng.common.config.JsonbTypeHandler}, updated_at = NOW() WHERE id = #{id}")
    int setHistory(@Param("id") Integer id,
                   @Param("history") Object history);

    /**
     * 按专业代码 + 专业组ID 批量查询（不受数据库主键变化影响）
     */
    @Select("<script>" +
            "SELECT * FROM t_admission_major_score " +
            "WHERE group_id = #{groupId} AND is_deleted = FALSE " +
            "AND major_code IN " +
            "<foreach collection='majorCodes' item='code' open='(' separator=',' close=')'>#{code}</foreach>" +
            "</script>")
    @Results({
            @Result(column = "constraints", property = "constraints", typeHandler = StringListTypeHandler.class),
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    List<AdmissionMajorScore> selectByGroupIdAndMajorCodes(
            @Param("groupId") Integer groupId,
            @Param("majorCodes") List<String> majorCodes);
}
