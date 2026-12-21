package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.config.StringListTypeHandler;
import com.haifeng.common.entity.algorithm.ProvinceReform;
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
public interface ProvinceReformMapper extends BaseMapper<ProvinceReform> {

    @Select("SELECT id FROM t_province_reform WHERE province = #{province} AND is_deleted = FALSE LIMIT 1")
    Long selectIdByProvince(@Param("province") String province);

    @Select("SELECT id FROM t_province_reform WHERE province = #{province} AND is_deleted = TRUE LIMIT 1")
    Long selectDeletedIdByProvince(@Param("province") String province);

    /**
     * 获取某省最早的改革年份
     * 适用于"改革后永远是新高考"的场景
     */
    @Select("SELECT MIN(reform_year) FROM t_province_reform WHERE province = #{province} AND is_deleted = FALSE")
    Short selectMinReformYearByProvince(@Param("province") String province);

    /*
     * subject_pool 是 text[] 列：手写 @Select 不会套用实体上的 typeHandler，
     * 所有返回 ProvinceReform 的自定义查询都必须用 @Results 显式声明 StringListTypeHandler。
     */

    @Select("SELECT * FROM t_province_reform WHERE id = #{id} AND is_deleted = TRUE")
    @Results({
            @Result(column = "subject_pool", property = "subjectPool", typeHandler = StringListTypeHandler.class)
    })
    ProvinceReform selectByIdIgnoreDeleted(@Param("id") Long id);

    @Update("<script>" +
            "UPDATE t_province_reform SET is_deleted = TRUE " +
            "WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            " AND is_deleted = FALSE" +
            "</script>")
    int batchSoftDelete(@Param("ids") List<Long> ids);

    @Select("<script>" +
            "SELECT * FROM t_province_reform " +
            "<where>" +
            "<if test='params.isDeleted != null'>AND is_deleted = #{params.isDeleted}</if>" +
            "</where>" +
            "ORDER BY province ASC" +
            "</script>")
    @Results({
            @Result(column = "subject_pool", property = "subjectPool", typeHandler = StringListTypeHandler.class)
    })
    IPage<ProvinceReform> selectPageCustom(Page<?> page, @Param("params") Map<String, Object> params);

    @Select("SELECT * FROM t_province_reform WHERE id = #{id}")
    @Results({
            @Result(column = "subject_pool", property = "subjectPool", typeHandler = StringListTypeHandler.class)
    })
    ProvinceReform selectByIdCustom(@Param("id") Long id);

    @Update("UPDATE t_province_reform SET is_deleted = #{isDeleted} WHERE id = #{id}")
    int updateIsDeletedById(@Param("id") Long id, @Param("isDeleted") Boolean isDeleted);

    @Update("<script>" +
            "UPDATE t_province_reform SET is_deleted = #{isDeleted} " +
            "WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            "</script>")
    int batchUpdateStatus(@Param("ids") List<Long> ids, @Param("isDeleted") Boolean isDeleted);

    @Delete("DELETE FROM t_province_reform WHERE id = #{id}")
    int hardDeleteById(@Param("id") Long id);

    @Delete("<script>" +
            "DELETE FROM t_province_reform WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>" +
            "#{id}" +
            "</foreach>" +
            "</script>")
    int batchHardDelete(@Param("ids") List<Long> ids);
}
