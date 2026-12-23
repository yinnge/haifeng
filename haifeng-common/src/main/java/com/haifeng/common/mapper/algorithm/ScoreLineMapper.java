package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.entity.algorithm.ScoreLine;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface ScoreLineMapper extends BaseMapper<ScoreLine> {

    @Select("SELECT id FROM t_score_line WHERE province = #{province} AND year = #{year} " +
            "AND subject_type = #{subjectType} AND line_type = #{lineType} AND is_deleted = FALSE LIMIT 1")
    Long selectIdByBusinessKey(@Param("province") String province,
                               @Param("year") Short year,
                               @Param("subjectType") String subjectType,
                               @Param("lineType") String lineType);

    @Select("SELECT id FROM t_score_line WHERE province = #{province} AND year = #{year} " +
            "AND subject_type = #{subjectType} AND line_type = #{lineType} AND is_deleted = TRUE LIMIT 1")
    Long selectDeletedIdByBusinessKey(@Param("province") String province,
                                      @Param("year") Short year,
                                      @Param("subjectType") String subjectType,
                                      @Param("lineType") String lineType);

    @Select("SELECT COUNT(*) FROM t_score_line WHERE province = #{province} AND year = #{year} " +
            "AND subject_type = #{subjectType} AND line_type = #{lineType} AND is_deleted = FALSE")
    int countByBusinessKey(@Param("province") String province,
                           @Param("year") Short year,
                           @Param("subjectType") String subjectType,
                           @Param("lineType") String lineType);

    @Select("SELECT COUNT(*) FROM t_score_line WHERE province = #{province} AND year = #{year} " +
            "AND line_type = #{lineType} AND is_deleted = FALSE")
    int countActiveByLineType(@Param("province") String province,
                              @Param("year") Short year,
                              @Param("lineType") String lineType);

    @Select({"<script>",
            "SELECT province, year, subject_type, line_type FROM t_score_line",
            "WHERE is_deleted = FALSE AND (",
            "<foreach collection='keys' item='k' separator=' OR '>",
            "(province = #{k.province} AND year = #{k.year} AND subject_type = #{k.subjectType} " +
                    "AND line_type = #{k.lineType})",
            "</foreach>",
            ")</script>"})
    List<ScoreLine> selectExistingByKeys(@Param("keys") List<Map<String, Object>> keys);

    @Select({"<script>",
            "SELECT id, province, year, subject_type, line_type FROM t_score_line",
            "WHERE is_deleted = TRUE AND (",
            "<foreach collection='keys' item='k' separator=' OR '>",
            "(province = #{k.province} AND year = #{k.year} AND subject_type = #{k.subjectType} " +
                    "AND line_type = #{k.lineType})",
            "</foreach>",
            ")</script>"})
    List<ScoreLine> selectDeletedByKeys(@Param("keys") List<Map<String, Object>> keys);

    @Select("SELECT * FROM t_score_line WHERE id = #{id}")
    ScoreLine selectByIdCustom(@Param("id") Long id);

    @Select("SELECT * FROM t_score_line WHERE id = #{id} AND is_deleted = TRUE")
    ScoreLine selectByIdIgnoreDeleted(@Param("id") Long id);

    @Select({"<script>",
            "SELECT * FROM t_score_line",
            "<where>",
            "<if test='params.isDeleted != null'>AND is_deleted = #{params.isDeleted} </if>",
            "<if test='params.province != null and params.province != \"\"'>AND province = #{params.province} </if>",
            "<if test='params.year != null'>AND year = #{params.year} </if>",
            "<if test='params.subjectType != null and params.subjectType != \"\"'>AND subject_type = #{params.subjectType} </if>",
            "<if test='params.lineType != null and params.lineType != \"\"'>AND line_type = #{params.lineType} </if>",
            "<if test='params.score != null'>AND score = #{params.score} </if>",
            "<if test='params.rankLine != null'>AND rank_line = #{params.rankLine} </if>",
            "<if test='params.remark != null and params.remark != \"\"'>AND remark LIKE CONCAT('%', #{params.remark}, '%') </if>",
            "</where>",
            "ORDER BY province ASC, year DESC, subject_type ASC, line_type ASC",
            "</script>"})
    IPage<ScoreLine> selectPageCustom(Page<?> page, @Param("params") Map<String, Object> params);

    @Update("UPDATE t_score_line SET is_deleted = #{isDeleted}, updated_at = NOW(), version = COALESCE(version, 0) + 1 WHERE id = #{id}")
    int updateIsDeletedById(@Param("id") Long id, @Param("isDeleted") Boolean isDeleted);

    /**
     * 自定义更新（绕过逻辑删除条件，用于软删除记录恢复/补空）。
     */
    @Update("UPDATE t_score_line SET province = #{province}, year = #{year}, subject_type = #{subjectType}, " +
            "line_type = #{lineType}, score = #{score}, rank_line = #{rankLine,jdbcType=INTEGER}, " +
            "remark = #{remark,jdbcType=VARCHAR}, is_deleted = #{isDeleted}, updated_at = NOW(), " +
            "version = COALESCE(version, 0) + 1 WHERE id = #{id}")
    int updateByIdCustom(ScoreLine entity);

    @Update("<script>" +
            "UPDATE t_score_line SET is_deleted = TRUE, updated_at = NOW(), version = COALESCE(version, 0) + 1 " +
            "WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            " AND is_deleted = FALSE" +
            "</script>")
    int batchSoftDelete(@Param("ids") List<Long> ids);

    @Delete("DELETE FROM t_score_line WHERE id = #{id}")
    int hardDeleteById(@Param("id") Long id);

    @Delete("<script>" +
            "DELETE FROM t_score_line WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            "</script>")
    int batchHardDelete(@Param("ids") List<Long> ids);
}
