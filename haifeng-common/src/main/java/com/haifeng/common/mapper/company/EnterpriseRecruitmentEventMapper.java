package com.haifeng.common.mapper.company;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.haifeng.common.entity.company.EnterpriseRecruitmentEvent;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface EnterpriseRecruitmentEventMapper extends BaseMapper<EnterpriseRecruitmentEvent> {

    @Select("SELECT * FROM t_enterprise_recruitment_event WHERE enterprise_id = #{enterpriseId} AND is_deleted = FALSE ORDER BY start_time ASC NULLS LAST, created_at DESC")
    List<EnterpriseRecruitmentEvent> selectByEnterpriseId(@Param("enterpriseId") Long enterpriseId);

    @Select("SELECT * FROM t_enterprise_recruitment_event WHERE enterprise_id = #{enterpriseId} AND title = #{title} AND is_deleted = FALSE LIMIT 1")
    EnterpriseRecruitmentEvent selectByEnterpriseIdAndTitle(@Param("enterpriseId") Long enterpriseId, @Param("title") String title);

    @Insert("<script>" +
            "INSERT INTO t_enterprise_recruitment_event " +
            "(id, enterprise_id, title, type, tags, start_time, end_time, school, venue, target_majors, position_names, is_closed, is_deleted, created_at, updated_at) " +
            "VALUES <foreach collection='list' item='e' separator=','>(" +
            "#{e.id}, #{e.enterpriseId}, #{e.title}, #{e.type}, " +
            "COALESCE(#{e.tags, typeHandler=com.haifeng.common.config.StringListTypeHandler, jdbcType=ARRAY}, ARRAY[]::TEXT[]), " +
            "#{e.startTime}, #{e.endTime}, #{e.school}, #{e.venue}, " +
            "COALESCE(#{e.targetMajors, typeHandler=com.haifeng.common.config.StringListTypeHandler, jdbcType=ARRAY}, ARRAY[]::TEXT[]), " +
            "COALESCE(#{e.positionNames, typeHandler=com.haifeng.common.config.StringListTypeHandler, jdbcType=ARRAY}, ARRAY[]::TEXT[]), " +
            "#{e.isClosed}, #{e.isDeleted}, #{e.createdAt}, #{e.updatedAt}" +
            ")</foreach></script>")
    void insertBatch(@Param("list") List<EnterpriseRecruitmentEvent> list);
}
