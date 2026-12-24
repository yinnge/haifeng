package com.haifeng.app.controller.algorithm.teacher;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentAddDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentQueryDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentUpdateDTO;
import com.haifeng.app.service.algorithm.teacher.TeacherStudentService;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentListVO;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireTeacher;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教师学生管理（仅老师身份可访问）
 */
@Validated
@RestController
@RequestMapping("/api/v1/app/teacher/students")
@RequiredArgsConstructor
@RequireLogin
@RequireTeacher
public class TeacherStudentController {

    private final TeacherStudentService teacherStudentService;

    /** 创建学生（姓名 + 完整高考档案） */
    @PostMapping
    public R<Long> create(@Valid @RequestBody TeacherStudentAddDTO dto) {
        return R.ok(teacherStudentService.createStudent(dto));
    }

    /** 学生列表（分页 + 可选姓名模糊） */
    @GetMapping
    public R<IPage<TeacherStudentListVO>> page(@Valid TeacherStudentQueryDTO dto) {
        return R.ok(teacherStudentService.pageStudents(dto));
    }

    /** 学生详情（姓名 + 档案） */
    @GetMapping("/{studentId}")
    public R<TeacherStudentVO> detail(@PathVariable @Min(1) Long studentId) {
        return R.ok(teacherStudentService.getStudent(studentId));
    }

    /** 更新档案 / 改名 */
    @PutMapping("/{studentId}")
    public R<Void> update(@PathVariable @Min(1) Long studentId,
                          @Valid @RequestBody TeacherStudentUpdateDTO dto) {
        teacherStudentService.updateStudent(studentId, dto);
        return R.ok();
    }

    /** 物理删除学生，并连带清空其志愿表 */
    @DeleteMapping("/{studentId}")
    public R<Void> delete(@PathVariable @Min(1) Long studentId) {
        teacherStudentService.deleteStudent(studentId);
        return R.ok();
    }
}
