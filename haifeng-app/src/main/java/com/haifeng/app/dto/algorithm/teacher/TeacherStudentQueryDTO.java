package com.haifeng.app.dto.algorithm.teacher;

import com.haifeng.common.dto.common.BasePageQueryDTO;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 教师学生列表查询 DTO（分页 + 可选按姓名模糊过滤）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TeacherStudentQueryDTO extends BasePageQueryDTO {

    @Size(max = 50, message = "姓名关键词最多50个字符")
    private String name;
}
