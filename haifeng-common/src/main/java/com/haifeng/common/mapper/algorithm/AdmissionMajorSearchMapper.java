package com.haifeng.common.mapper.algorithm;

import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorMatchCount;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorMatchFlag;
import com.haifeng.common.mapper.algorithm.query.AdmissionMajorSearchCandidate;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_CATALOG_MAJOR_CTE;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_DETAIL_MATCH;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_BASE_WHERE;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_FILTER_JOIN;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_FROM;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_JOIN_IF_NEEDED;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_MAJOR_SUBJECT_MATCH;

@Mapper
public interface AdmissionMajorSearchMapper {

    // 每条明细只占一行，且必须由当前明细同时满足目录与限制条件。
    String APP_MAJOR_FROM = APP_GROUP_FROM + " JOIN t_admission_major_score m ON m.group_id = g.id ";
    // 专业优先：每条明细必须由当前行 m 自身满足选科要求，不用组级 EXISTS 放宽。
    String APP_MAJOR_WHERE = APP_GROUP_BASE_WHERE + APP_DETAIL_MATCH + APP_MAJOR_SUBJECT_MATCH
            + """
            <if test='criteria.majorName != null and criteria.majorName != ""'>
              AND m.major_name LIKE '%' || #{criteria.majorName} || '%'
            </if>
            """;

    // 只投影来源年份的实际录取人数和计划招生人数，不传输 history；排序使用计划人数。
    String APP_MAJOR_SELECT = """
            SELECT m.id, m.group_id, g.year AS source_year, g.batch,
                   (SELECT CASE WHEN pg_input_is_valid(h.entry ->> 'admissionCount', 'integer')
                                THEN (h.entry ->> 'admissionCount')::integer END
                    FROM jsonb_array_elements(
                      CASE WHEN jsonb_typeof(m.history) = 'array' THEN m.history ELSE '[]'::jsonb END
                    ) WITH ORDINALITY AS h(entry, position)
                    WHERE h.entry ->> 'year' = g.year::text
                    ORDER BY h.position
                    LIMIT 1) AS major_admission_count,
                    fn_admission_enrollment_count(m.history, g.year) AS major_enrollment_count
            """;

    String APP_MAJOR_ORDER = """
            ORDER BY
              <choose>
                <when test='criteria.sort != null and criteria.sort.enrollmentCountAscending'>major_enrollment_count ASC NULLS LAST,</when>
                <when test='criteria.sort != null and criteria.sort.enrollmentCountDescending'>major_enrollment_count DESC NULLS LAST,</when>
                <when test='criteria.sort != null and criteria.sort.name() == "RECOMMENDATION_RATE_ASC"'>u.recommendation_rate ASC NULLS LAST,</when>
                <when test='criteria.sort != null and criteria.sort.name() == "RECOMMENDATION_RATE_DESC"'>u.recommendation_rate DESC NULLS LAST,</when>
              </choose>
              g.year DESC, g.id ASC, m.id ASC
            """;

    String APP_MAJOR_SELECTION = "<script>" + APP_CATALOG_MAJOR_CTE + APP_MAJOR_SELECT + APP_MAJOR_FROM
            + APP_GROUP_JOIN_IF_NEEDED + APP_MAJOR_WHERE + APP_MAJOR_ORDER;

    // 院校优先：只判断单条有效明细自身是否命中全部明细级条件，不重复做组级筛选。
    String APP_MAJOR_DETAIL_MATCH_EXPR = "CASE WHEN 1=1 "
            + APP_DETAIL_MATCH
            + """
            <if test='criteria.majorName != null and criteria.majorName != ""'>
              AND m.major_name LIKE '%' || #{criteria.majorName} || '%'
            </if>
            """
            + APP_MAJOR_SUBJECT_MATCH
            + " THEN TRUE ELSE FALSE END";

    String APP_MAJOR_GROUP_FILTER = """
            WHERE m.group_id IN
            <foreach collection='groupIds' item='groupId' open='(' separator=',' close=')'>
              #{groupId}
            </foreach>
              AND m.is_deleted = FALSE
            """;

    @Select(APP_MAJOR_SELECTION + "LIMIT #{size} OFFSET #{offset}</script>")
    @Results(id = "majorSearchCandidate")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Integer.class, id = true),
            @Arg(column = "group_id", javaType = Integer.class),
            @Arg(column = "source_year", javaType = Short.class),
            @Arg(column = "batch", javaType = String.class),
            @Arg(column = "major_admission_count", javaType = Integer.class),
            @Arg(column = "major_enrollment_count", javaType = Integer.class)
    })
    List<AdmissionMajorSearchCandidate> selectPageByCondition(@Param("criteria") AdmissionGroupCriteria criteria,
                                                               @Param("size") int size, @Param("offset") long offset);

    @Select(APP_MAJOR_SELECTION + "</script>")
    @ResultMap("majorSearchCandidate")
    List<AdmissionMajorSearchCandidate> selectCandidatesByCondition(@Param("criteria") AdmissionGroupCriteria criteria);

    @Select("<script>" + APP_CATALOG_MAJOR_CTE + "SELECT COUNT(*)" + APP_MAJOR_FROM + APP_GROUP_FILTER_JOIN
            + APP_MAJOR_WHERE + "</script>")
    long countByCondition(@Param("criteria") AdmissionGroupCriteria criteria);

    @Select("<script>" + APP_CATALOG_MAJOR_CTE
            + "SELECT m.id, " + APP_MAJOR_DETAIL_MATCH_EXPR + " AS matched "
            + "FROM t_admission_major_score m " + APP_MAJOR_GROUP_FILTER + "</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Integer.class, id = true),
            @Arg(column = "matched", javaType = Boolean.class)
    })
    List<AdmissionMajorMatchFlag> selectGroupMatchFlags(@Param("criteria") AdmissionGroupCriteria criteria,
                                                        @Param("groupIds") List<Integer> groupIds);

    @Select("<script>" + APP_CATALOG_MAJOR_CTE
            + "SELECT grouped.group_id, "
            + "COUNT(*) FILTER (WHERE grouped.matched) AS matched_count, "
            + "COUNT(*) FILTER (WHERE NOT grouped.matched) AS other_count "
            + "FROM (SELECT m.group_id, " + APP_MAJOR_DETAIL_MATCH_EXPR + " AS matched "
            + "FROM t_admission_major_score m " + APP_MAJOR_GROUP_FILTER + ") grouped "
            + "GROUP BY grouped.group_id</script>")
    @ConstructorArgs({
            @Arg(column = "group_id", javaType = Integer.class, id = true),
            @Arg(column = "matched_count", javaType = Long.class),
            @Arg(column = "other_count", javaType = Long.class)
    })
    List<AdmissionMajorMatchCount> countGroupMatches(@Param("criteria") AdmissionGroupCriteria criteria,
                                                     @Param("groupIds") List<Integer> groupIds);
}
