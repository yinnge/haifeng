package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.entity.algorithm.GaokaoBatch;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface GaokaoBatchMapper extends BaseMapper<GaokaoBatch> {

    @Select("SELECT id FROM t_batch WHERE province = #{province} AND year = #{year} AND batch_code = #{batchCode} " +
            "AND COALESCE(stage, '') = #{stage} AND is_deleted = FALSE LIMIT 1")
    Long selectIdByBusinessKey(@Param("province") String province,
                               @Param("year") Short year,
                               @Param("batchCode") String batchCode,
                               @Param("stage") String stage);

    @Select("SELECT id FROM t_batch WHERE province = #{province} AND year = #{year} AND batch_code = #{batchCode} " +
            "AND COALESCE(stage, '') = #{stage} AND is_deleted = TRUE LIMIT 1")
    Long selectDeletedIdByBusinessKey(@Param("province") String province,
                                      @Param("year") Short year,
                                      @Param("batchCode") String batchCode,
                                      @Param("stage") String stage);

    @Select("SELECT COUNT(*) FROM t_batch WHERE province = #{province} AND year = #{year} AND batch_code = #{batchCode} " +
            "AND COALESCE(stage, '') = #{stage} AND is_deleted = FALSE")
    int countByBusinessKey(@Param("province") String province,
                           @Param("year") Short year,
                           @Param("batchCode") String batchCode,
                           @Param("stage") String stage);

    @Select({"<script>",
            "SELECT province, year, batch_code, stage FROM t_batch",
            "WHERE is_deleted = FALSE AND (",
            "<foreach collection='keys' item='k' separator=' OR '>",
            "(province = #{k.province} AND year = #{k.year} AND batch_code = #{k.batchCode} " +
                    "AND COALESCE(stage, '') = #{k.stage})",
            "</foreach>",
            ")</script>"})
    List<GaokaoBatch> selectExistingByKeys(@Param("keys") List<Map<String, Object>> keys);

    @Select({"<script>",
            "SELECT id, province, year, batch_code, stage FROM t_batch",
            "WHERE is_deleted = TRUE AND (",
            "<foreach collection='keys' item='k' separator=' OR '>",
            "(province = #{k.province} AND year = #{k.year} AND batch_code = #{k.batchCode} " +
                    "AND COALESCE(stage, '') = #{k.stage})",
            "</foreach>",
            ")</script>"})
    List<GaokaoBatch> selectDeletedByKeys(@Param("keys") List<Map<String, Object>> keys);

    @Select("SELECT * FROM t_batch WHERE id = #{id}")
    GaokaoBatch selectByIdCustom(@Param("id") Long id);

    @Select("SELECT * FROM t_batch WHERE id = #{id} AND is_deleted = TRUE")
    GaokaoBatch selectByIdIgnoreDeleted(@Param("id") Long id);

    @Select({"<script>",
            "SELECT * FROM t_batch",
            "<where>",
            "<if test='params.isDeleted != null'>AND is_deleted = #{params.isDeleted} </if>",
            "<if test='params.province != null and params.province != \"\"'>AND province = #{params.province} </if>",
            "<if test='params.year != null'>AND year = #{params.year} </if>",
            "<if test='params.batchCode != null and params.batchCode != \"\"'>AND batch_code = #{params.batchCode} </if>",
            "<if test='params.stage != null and params.stage != \"\"'>AND stage = #{params.stage} </if>",
            "<if test='params.batchName != null and params.batchName != \"\"'>AND batch_name LIKE CONCAT('%', #{params.batchName}, '%') </if>",
            "<if test='params.volunteerMode != null and params.volunteerMode != \"\"'>AND volunteer_mode = #{params.volunteerMode} </if>",
            "<if test='params.eligibilityLineType != null and params.eligibilityLineType != \"\"'>AND eligibility_line_type = #{params.eligibilityLineType} </if>",
            "</where>",
            "ORDER BY province ASC, year DESC, sort_no ASC NULLS LAST, batch_code ASC, stage ASC",
            "</script>"})
    IPage<GaokaoBatch> selectPageCustom(Page<?> page, @Param("params") Map<String, Object> params);

    @Update("UPDATE t_batch SET is_deleted = #{isDeleted}, updated_at = NOW(), version = version + 1 WHERE id = #{id}")
    int updateIsDeletedById(@Param("id") Long id, @Param("isDeleted") Boolean isDeleted);

    /**
     * 自定义更新（绕过逻辑删除条件，用于软删除记录恢复/补空）。
     */
    @Update("UPDATE t_batch SET province = #{province}, year = #{year}, batch_code = #{batchCode}, " +
            "stage = #{stage,jdbcType=VARCHAR}, batch_name = #{batchName}, volunteer_mode = #{volunteerMode}, " +
            "group_count = #{groupCount,jdbcType=SMALLINT}, eligibility_line_type = #{eligibilityLineType}, " +
            "sort_no = #{sortNo,jdbcType=SMALLINT}, is_deleted = #{isDeleted}, updated_at = NOW(), " +
            "version = COALESCE(version, 0) + 1 WHERE id = #{id}")
    int updateByIdCustom(GaokaoBatch entity);

    @Update("<script>" +
            "UPDATE t_batch SET is_deleted = TRUE, updated_at = NOW(), version = COALESCE(version, 0) + 1 " +
            "WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            " AND is_deleted = FALSE" +
            "</script>")
    int batchSoftDelete(@Param("ids") List<Long> ids);

    @Delete("DELETE FROM t_batch WHERE id = #{id}")
    int hardDeleteById(@Param("id") Long id);

    @Delete("<script>" +
            "DELETE FROM t_batch WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            "</script>")
    int batchHardDelete(@Param("ids") List<Long> ids);

    @Select("SELECT COUNT(*) FROM t_batch WHERE province = #{province} AND year = #{year} " +
            "AND eligibility_line_type = #{lineType} AND is_deleted = FALSE")
    int countActiveByLineType(@Param("province") String province,
                              @Param("year") Short year,
                              @Param("lineType") String lineType);
}
