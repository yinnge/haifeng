package com.haifeng.common.mapper.algorithm;

import com.haifeng.common.mapper.algorithm.query.AdmissionGroupCriteria;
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
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_CATALOG_MAJOR_MATCH;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_BASE_WHERE;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_FILTER_JOIN;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_FROM;
import static com.haifeng.common.mapper.algorithm.AdmissionGroupMapper.APP_GROUP_JOIN_IF_NEEDED;

@Mapper
public interface AdmissionMajorSearchMapper {

    // 每条明细只占一行；筛选所选目录时必须是这一条明细命中，而不是同组别的明细命中。
    String APP_MAJOR_FROM = APP_GROUP_FROM + " JOIN t_admission_major_score m ON m.group_id = g.id ";
    String APP_MAJOR_WHERE = APP_GROUP_BASE_WHERE + """
              AND m.is_deleted = FALSE
            <if test='criteria.catalogMajorFilter'>
            """ + APP_CATALOG_MAJOR_MATCH + "</if>";

    // 仅读取专业所属组源年份的录取人数，不传输 history。推免率/安全系数排序不依赖此列。
    // 源年份缺失或异常值都视为无录取人数；相同年份重复时取 JSON 中的第一条。
    String APP_MAJOR_SELECT = """
            SELECT m.id, m.group_id, g.year AS source_year, g.batch,
                   (SELECT CASE WHEN pg_input_is_valid(h.entry ->> 'admissionCount', 'integer')
                                THEN (h.entry ->> 'admissionCount')::integer END
                    FROM jsonb_array_elements(
                      CASE WHEN jsonb_typeof(m.history) = 'array' THEN m.history ELSE '[]'::jsonb END
                    ) WITH ORDINALITY AS h(entry, position)
                    WHERE h.entry ->> 'year' = g.year::text
                    ORDER BY h.position
                    LIMIT 1) AS major_admission_count
            """;

    String APP_MAJOR_ORDER = """
            ORDER BY
              <choose>
                <when test='criteria.sort == null'>major_admission_count DESC NULLS LAST,</when>
                <when test='criteria.sort.name() == "ADMISSION_COUNT_ASC"'>major_admission_count ASC NULLS LAST,</when>
                <when test='criteria.sort.name() == "ADMISSION_COUNT_DESC"'>major_admission_count DESC NULLS LAST,</when>
                <when test='criteria.sort.name() == "RECOMMENDATION_RATE_ASC"'>u.recommendation_rate ASC NULLS LAST,</when>
                <when test='criteria.sort.name() == "RECOMMENDATION_RATE_DESC"'>u.recommendation_rate DESC NULLS LAST,</when>
              </choose>
              g.year DESC, g.id ASC, m.id ASC
            """;

    String APP_MAJOR_SELECTION = "<script>" + APP_CATALOG_MAJOR_CTE + APP_MAJOR_SELECT + APP_MAJOR_FROM
            + APP_GROUP_JOIN_IF_NEEDED + APP_MAJOR_WHERE + APP_MAJOR_ORDER;

    @Select(APP_MAJOR_SELECTION + "LIMIT #{size} OFFSET #{offset}</script>")
    @Results(id = "majorSearchCandidate")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Integer.class, id = true),
            @Arg(column = "group_id", javaType = Integer.class),
            @Arg(column = "source_year", javaType = Short.class),
            @Arg(column = "batch", javaType = String.class),
            @Arg(column = "major_admission_count", javaType = Integer.class)
    })
    List<AdmissionMajorSearchCandidate> selectPageByCondition(@Param("criteria") AdmissionGroupCriteria criteria,
                                                               @Param("size") int size, @Param("offset") long offset);

    @Select(APP_MAJOR_SELECTION + "</script>")
    @ResultMap("majorSearchCandidate")
    List<AdmissionMajorSearchCandidate> selectCandidatesByCondition(@Param("criteria") AdmissionGroupCriteria criteria);

    @Select("<script>" + APP_CATALOG_MAJOR_CTE + "SELECT COUNT(*)" + APP_MAJOR_FROM + APP_GROUP_FILTER_JOIN
            + APP_MAJOR_WHERE + "</script>")
    long countByCondition(@Param("criteria") AdmissionGroupCriteria criteria);
}
