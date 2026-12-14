package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.config.JsonbTypeHandler;
import com.haifeng.common.config.StringListTypeHandler;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface AdmissionGroupMapper extends BaseMapper<AdmissionGroup> {

    /**
     * 按ID查询（自定义SQL绕过全局逻辑删除，可查到已禁用记录）。
     * subjects 是数组列，必须用 @Results 显式声明 StringListTypeHandler。
     */
    @Select("SELECT * FROM t_admission_group WHERE id = #{id} LIMIT 1")
    @Results({
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    AdmissionGroup findByIdIgnoreLogicDelete(@Param("id") Integer id);

    @Update("UPDATE t_admission_group SET is_deleted = #{isDeleted} WHERE id = #{id}")
    int updateIsDeletedById(@Param("id") Integer id, @Param("isDeleted") Boolean isDeleted);

    /**
     * 物理删除（自定义SQL不被全局逻辑删除拦截器转换，可删除已禁用记录）。
     * 明细表 t_admission_major_score.group_id 外键 ON DELETE CASCADE 会级联物理删除。
     */
    @Delete("DELETE FROM t_admission_group WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Integer id);

    @Delete("<script>DELETE FROM t_admission_group WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    int physicalDeleteBatchIds(@Param("ids") List<Integer> ids);

    /**
     * 自定义全量更新（绕过 MP 的 @Version 拦截器和逻辑删除过滤器）。
     * subjects 是 PostgreSQL text[] 数组列，通过 typeHandler 显式指定。
     */
    @Update("UPDATE t_admission_group SET " +
            "university_id = #{universityId}, university_name = #{universityName}, city_name = #{cityName}, " +
            "year = #{year}, province = #{province}, batch = #{batch}, " +
            "enrollment_code = #{enrollmentCode}, group_code = #{groupCode}, group_name = #{groupName}, " +
            "subjects = #{subjects,typeHandler=com.haifeng.common.config.StringListTypeHandler}, " +
            "requirement_type = #{requirementType}, description = #{description}, " +
            "updated_at = NOW() " +
            "WHERE id = #{id}")
    int updateByIdCustom(AdmissionGroup entity);

    @Select("SELECT id FROM t_admission_group " +
            "WHERE university_id = #{universityId} " +
            "AND year = #{year} " +
            "AND province = #{province} " +
            "AND batch = #{batch} " +
            "AND group_code = #{groupCode} " +
            "AND is_deleted = FALSE " +
            "LIMIT 1")
    Integer selectIdByBusinessKey(
            @Param("universityId") Long universityId,
            @Param("year") Short year,
            @Param("province") String province,
            @Param("batch") String batch,
            @Param("groupCode") String groupCode);

    /**
     * 分页查询（含已禁用）。subjects 是数组列，
     * 自定义 @Select 不套 typeHandler，必须用 @Results 显式声明 StringListTypeHandler。
     */
    @Select("<script>" +
            "SELECT * FROM t_admission_group" +
            "<where>" +
            "<if test='isDeleted != null'>AND is_deleted = #{isDeleted} </if>" +
            "<if test='universityName != null and universityName != \"\"'>" +
            "AND (university_name LIKE '%' || #{universityName} || '%' OR EXISTS (" +
            "  SELECT 1 FROM t_universities WHERE id = t_admission_group.university_id AND name LIKE '%' || #{universityName} || '%'" +
            ")) " +
            "</if>" +
            "<if test='year != null'>AND year = #{year} </if>" +
            "<if test='province != null and province != \"\"'>AND province = #{province} </if>" +
            "<if test='requirementType != null and requirementType != \"\"'>AND requirement_type = #{requirementType} </if>" +
            "<if test='enrollmentCode != null and enrollmentCode != \"\"'>AND enrollment_code LIKE '%' || #{enrollmentCode} || '%' </if>" +
            "<if test='groupCode != null and groupCode != \"\"'>AND group_code LIKE '%' || #{groupCode} || '%' </if>" +
            "<if test='groupName != null and groupName != \"\"'>AND group_name LIKE '%' || #{groupName} || '%' </if>" +
            "</where>" +
            "ORDER BY year DESC, university_id ASC, group_code ASC" +
            "</script>")
    @Results({
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    IPage<AdmissionGroup> selectPageIgnoreLogicDelete(Page<AdmissionGroup> page,
                                                       @Param("isDeleted") Boolean isDeleted,
                                                       @Param("universityName") String universityName,
                                                       @Param("year") Short year,
                                                       @Param("province") String province,
                                                       @Param("requirementType") String requirementType,
                                                       @Param("enrollmentCode") String enrollmentCode,
                                                       @Param("groupCode") String groupCode,
                                                       @Param("groupName") String groupName);

    @Select("SELECT * FROM fn_recalc_all_groups()")
    Integer recalcAllGroups();

    // 分页、计数和安全系数筛选共用目录条件；选科规则与 SubjectMatcher 一致。
    String APP_GROUP_WHERE = "WHERE province = #{province} " +
            "AND (batch = #{batch} OR batch LIKE #{batchPattern} OR #{batch} LIKE '%' || batch || '%') " +
            "AND year BETWEEN #{startYear} AND #{endYear} " +
            "AND is_deleted = FALSE " +
            "<if test='universityName != null and universityName != \"\"'>" +
            "AND university_name LIKE '%' || #{universityName} || '%' " +
            "</if>" +
            "<if test='cityName != null and cityName != \"\"'>" +
            "AND city_name LIKE '%' || #{cityName} || '%' " +
            "</if>" +
            "<if test='groupName != null and groupName != \"\"'>" +
            "AND group_name LIKE '%' || #{groupName} || '%' " +
            "</if>" +
            "<if test='enrollmentCode != null and enrollmentCode != \"\"'>" +
            "AND enrollment_code LIKE '%' || #{enrollmentCode} || '%' " +
            "</if>" +
            "<if test='subjectFilter'>" +
            "AND CASE " +
            "  WHEN subjects IS NULL OR subjects = '{}' THEN TRUE " +
            "  WHEN subjects IN (ARRAY['文科'], ARRAY['理科']) THEN #{userSubjects}::text[] @&gt; subjects " +
            "  WHEN requirement_type = '不限' THEN TRUE " +
            "  WHEN requirement_type IN ('2选1', '3选1') THEN subjects &amp;&amp; #{userSubjects}::text[] " +
            "  WHEN requirement_type IN ('必选1', '必选2', '必选3') THEN #{userSubjects}::text[] @&gt; subjects " +
            "  ELSE FALSE END " +
            "</if>";

    String APP_GROUP_ORDER = "ORDER BY year DESC, min_rank ASC NULLS LAST, id ASC ";

    @Select("<script>SELECT * FROM t_admission_group " + APP_GROUP_WHERE + APP_GROUP_ORDER +
            "LIMIT #{size} OFFSET #{offset}</script>")
    @Results({
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    List<AdmissionGroup> selectPageByCondition(
            @Param("province") String province,
            @Param("batch") String batch,
            @Param("startYear") short startYear,
            @Param("endYear") short endYear,
            @Param("subjectFilter") boolean subjectFilter,
            @Param("userSubjects") String userSubjects,
            @Param("universityName") String universityName,
            @Param("cityName") String cityName,
            @Param("groupName") String groupName,
            @Param("enrollmentCode") String enrollmentCode,
            @Param("batchPattern") String batchPattern,
            @Param("size") int size,
            @Param("offset") int offset);

    /** 查询全部匹配的专业组，供安全系数筛选使用。 */
    @Select("<script>SELECT * FROM t_admission_group " + APP_GROUP_WHERE + APP_GROUP_ORDER + "</script>")
    @Results({
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    List<AdmissionGroup> selectAllByCondition(
            @Param("province") String province,
            @Param("batch") String batch,
            @Param("startYear") short startYear,
            @Param("endYear") short endYear,
            @Param("subjectFilter") boolean subjectFilter,
            @Param("userSubjects") String userSubjects,
            @Param("universityName") String universityName,
            @Param("cityName") String cityName,
            @Param("groupName") String groupName,
            @Param("enrollmentCode") String enrollmentCode,
            @Param("batchPattern") String batchPattern);

    @Select("<script>SELECT COUNT(*) FROM t_admission_group " + APP_GROUP_WHERE + "</script>")
    long countByCondition(
            @Param("province") String province,
            @Param("batch") String batch,
            @Param("startYear") short startYear,
            @Param("endYear") short endYear,
            @Param("subjectFilter") boolean subjectFilter,
            @Param("userSubjects") String userSubjects,
            @Param("universityName") String universityName,
            @Param("cityName") String cityName,
            @Param("groupName") String groupName,
            @Param("enrollmentCode") String enrollmentCode,
            @Param("batchPattern") String batchPattern);
}
