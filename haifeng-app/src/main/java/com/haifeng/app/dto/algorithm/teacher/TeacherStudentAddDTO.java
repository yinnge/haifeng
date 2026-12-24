package com.haifeng.app.dto.algorithm.teacher;

import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 教师创建学生请求 DTO
 * <p>学生姓名 + 完整高考档案（档案字段校验与普通会员一致，复用 {@link GaokaoArchiveSaveDTO}）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TeacherStudentAddDTO extends GaokaoArchiveSaveDTO {

    @NotBlank(message = "学生姓名不能为空")
    @Size(max = 50, message = "学生姓名最多50个字符")
    private String name;
}
