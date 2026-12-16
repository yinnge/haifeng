package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.common.config.JsonbTypeHandler;
import com.haifeng.common.config.StringListTypeHandler;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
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

    /**
     * 某省出现过的全部批次值（去重）。
     * <p>
     * 批次匹配语义原来是 SQL 里的「等值 OR 双向 LIKE」，无法走索引。改为在 Java 侧
     * 用这份字典解析出等值候选集，SQL 只需 {@code batch = ANY(...)} 即可命中索引。
     * 批次值只在导入招生计划时变化，调用方应带短 TTL 缓存。
     */
    @Select("SELECT DISTINCT batch FROM t_admission_group " +
            "WHERE province = #{province} AND is_deleted = FALSE AND batch IS NOT NULL")
    List<String> selectDistinctBatchesByProvince(@Param("province") String province);

    String APP_GROUP_FROM = " FROM t_admission_group g ";
    String APP_UNIVERSITY_JOIN = " LEFT JOIN t_universities u ON u.id = g.university_id AND u.status = 1 ";
    String APP_GROUP_JOIN_IF_NEEDED = """
            <if test='criteria.universityFilter or (criteria.sort != null and criteria.sort.recommendationRate)'>
                """ + APP_UNIVERSITY_JOIN + "</if>";

    String APP_GROUP_FILTER_JOIN = "<if test='criteria.universityFilter'>" + APP_UNIVERSITY_JOIN + "</if>";

    // 只解析一次所选有效目录。无目录 ID 的明细只能用精确名称匹配，且重名检查包含下架目录。
    String APP_CATALOG_MAJOR_CTE = """
            <if test='criteria.catalogMajorFilter'>
              WITH selected_catalog_major AS (
                SELECT catalog.id,
                       CASE WHEN NOT EXISTS (
                         SELECT 1 FROM t_major other
                         WHERE other.major_name = catalog.major_name AND other.id != catalog.id
                       ) THEN catalog.major_name END AS unique_name
                FROM t_major catalog
                WHERE catalog.status = 1
                  AND catalog.id IN
                  <foreach collection='criteria.catalogMajorIds' item='catalogId' open='(' separator=',' close=')'>
                    #{catalogId}
                  </foreach>
              )
            </if>
            """;

    // 明细表别名 m；已关联目录的明细不按名称或招生专业代码回退。
    String APP_CATALOG_MAJOR_MATCH = """
            AND (m.major_id IN (SELECT id FROM selected_catalog_major)
              OR (m.major_id IS NULL AND m.major_name IN (SELECT unique_name FROM selected_catalog_major)))
            """;

    // 分页、计数和安全系数候选集共用目录条件。g.province 是招生省份，不是院校所在地。
    // 批次在 Java 侧解析成等值候选集，SQL 保持 batch = ANY(...) 以利用索引。
    String APP_GROUP_BASE_WHERE = """
            WHERE g.province = #{criteria.province}
              AND g.batch = ANY(#{criteria.batchAliases}::text[])
              AND g.year BETWEEN #{criteria.startYear} AND #{criteria.endYear}
              AND g.is_deleted = FALSE
            <if test='criteria.universityName != null and criteria.universityName != ""'>
              AND g.university_name LIKE '%' || #{criteria.universityName} || '%'
            </if>
            <if test='!criteria.locationFilter and criteria.cityName != null and criteria.cityName != ""'>
              AND g.city_name LIKE '%' || #{criteria.cityName} || '%'
            </if>
            <if test='criteria.groupName != null and criteria.groupName != ""'>
              AND g.group_name LIKE '%' || #{criteria.groupName} || '%'
            </if>
            <if test='criteria.enrollmentCode != null and criteria.enrollmentCode != ""'>
              AND g.enrollment_code LIKE '%' || #{criteria.enrollmentCode} || '%'
            </if>
            <if test='criteria.subjectFilter'>
              AND CASE
                WHEN g.subjects IS NULL OR g.subjects = '{}' THEN TRUE
                WHEN g.subjects IN (ARRAY['文科'], ARRAY['理科']) THEN #{criteria.userSubjects}::text[] @&gt; g.subjects
                WHEN g.requirement_type = '不限' THEN TRUE
                WHEN g.requirement_type IN ('2选1', '3选1') THEN g.subjects &amp;&amp; #{criteria.userSubjects}::text[]
                WHEN g.requirement_type IN ('必选1', '必选2', '必选3') THEN #{criteria.userSubjects}::text[] @&gt; g.subjects
                ELSE FALSE END
            </if>
            <if test='criteria.locationFilter'>
              AND <foreach collection='criteria.locations' item='location' open='(' separator=' OR ' close=')'>
                (u.province_name = #{location.provinceName}
                 <if test='location.cities != null and !location.cities.isEmpty()'>
                   AND u.city_name = ANY(#{location.cities,typeHandler=com.haifeng.common.config.StringListTypeHandler})
                 </if>)
              </foreach>
            </if>
            <if test='criteria.tags != null and !criteria.tags.isEmpty()'>
              AND u.tags &amp;&amp; #{criteria.tags,typeHandler=com.haifeng.common.config.StringListTypeHandler}
            </if>
            <if test='criteria.famousUnion != null and !criteria.famousUnion.isEmpty()'>
              AND u.famous_union &amp;&amp; #{criteria.famousUnion,typeHandler=com.haifeng.common.config.StringListTypeHandler}
            </if>
            <if test='criteria.nature != null and !criteria.nature.isEmpty()'>
              AND u.nature = ANY(#{criteria.nature,typeHandler=com.haifeng.common.config.StringListTypeHandler})
            </if>
            <if test='criteria.educationLevel != null and !criteria.educationLevel.isEmpty()'>
              AND u.education_level = ANY(#{criteria.educationLevel,typeHandler=com.haifeng.common.config.StringListTypeHandler})
            </if>
            <if test='criteria.category != null and !criteria.category.isEmpty()'>
              AND u.category = ANY(#{criteria.category,typeHandler=com.haifeng.common.config.StringListTypeHandler})
            </if>
            <if test='criteria.department != null and !criteria.department.isEmpty()'>
              AND u.department = ANY(#{criteria.department,typeHandler=com.haifeng.common.config.StringListTypeHandler})
            </if>
            """;

    String APP_GROUP_WHERE = APP_GROUP_BASE_WHERE + """
            <if test='criteria.catalogMajorFilter'>
              AND EXISTS (
                SELECT 1 FROM t_admission_major_score m
                WHERE m.group_id = g.id AND m.is_deleted = FALSE
                """ + APP_CATALOG_MAJOR_MATCH + """
              )
            </if>
            """;

    // 固定 SQL 分支，外部 sort 值不拼入 SQL；动态安全系数由服务层排序。
    String APP_GROUP_ORDER = """
            ORDER BY
              <choose>
                <when test='criteria.sort == null'>g.admission_count DESC NULLS LAST,</when>
                <when test='criteria.sort.name() == "ADMISSION_COUNT_ASC"'>g.admission_count ASC NULLS LAST,</when>
                <when test='criteria.sort.name() == "ADMISSION_COUNT_DESC"'>g.admission_count DESC NULLS LAST,</when>
                <when test='criteria.sort.name() == "RECOMMENDATION_RATE_ASC"'>u.recommendation_rate ASC NULLS LAST,</when>
                <when test='criteria.sort.name() == "RECOMMENDATION_RATE_DESC"'>u.recommendation_rate DESC NULLS LAST,</when>
              </choose>
              g.year DESC, g.min_rank ASC NULLS LAST, g.id ASC
            """;

    @Select("<script>" + APP_CATALOG_MAJOR_CTE + "SELECT g.*" + APP_GROUP_FROM + APP_GROUP_JOIN_IF_NEEDED
            + APP_GROUP_WHERE + APP_GROUP_ORDER + "LIMIT #{size} OFFSET #{offset}</script>")
    @Results({
            @Result(column = "subjects", property = "subjects", typeHandler = StringListTypeHandler.class),
            @Result(column = "history", property = "history", typeHandler = JsonbTypeHandler.class)
    })
    List<AdmissionGroup> selectPageByCondition(@Param("criteria") AdmissionGroupCriteria criteria,
                                               @Param("size") int size, @Param("offset") long offset);

    /** 只取计算所需轻量列。服务层利用稳定排序保留此处的同值顺序，再切页回查完整行。 */
    @Select("<script>" + APP_CATALOG_MAJOR_CTE + "SELECT g.id, g.year, g.batch" + APP_GROUP_FROM
            + APP_GROUP_JOIN_IF_NEEDED + APP_GROUP_WHERE + APP_GROUP_ORDER + "</script>")
    List<AdmissionGroup> selectCandidatesByCondition(@Param("criteria") AdmissionGroupCriteria criteria);

    @Select("<script>" + APP_CATALOG_MAJOR_CTE + "SELECT COUNT(*)" + APP_GROUP_FROM + APP_GROUP_FILTER_JOIN
            + APP_GROUP_WHERE + "</script>")
    long countByCondition(@Param("criteria") AdmissionGroupCriteria criteria);
}
