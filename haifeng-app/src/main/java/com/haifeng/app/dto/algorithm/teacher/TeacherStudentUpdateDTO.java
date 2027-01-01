package com.haifeng.app.dto.algorithm.teacher;

import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 教师更新学生请求 DTO
 * <p>更新档案（教师代填场景放宽省份/年份/选科/批次，不锁定）+ 可选改名（name 为空则不改名）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TeacherStudentUpdateDTO extends GaokaoArchiveSaveDTO {

    @Size(max = 50, message = "学生姓名最多50个字符")
    private String name;
}
