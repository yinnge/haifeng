package com.haifeng.app.vo.algorithm.teacher;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 教师学生列表摘要 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeacherStudentListVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String name;

    private String gaokaoProvince;

    private Short gaokaoYear;

    private Integer score;

    private String subjectType;

    /** 是否已建档（创建学生即建档，恒为 true） */
    private Boolean hasArchive;

    /** 是否已填报（有志愿表） */
    private Boolean hasPlan;
}
