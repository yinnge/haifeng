package com.haifeng.app.service.algorithm.teacher;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentAddDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentQueryDTO;
import com.haifeng.app.dto.algorithm.teacher.TeacherStudentUpdateDTO;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentListVO;
import com.haifeng.app.vo.algorithm.teacher.TeacherStudentVO;
import com.haifeng.common.entity.algorithm.teacher.TeacherStudent;

/**
 * 教师学生管理服务
 */
public interface TeacherStudentService {

    /**
     * 创建学生（姓名 + 完整高考档案），返回学生ID
     */
    Long createStudent(TeacherStudentAddDTO dto);

    /**
     * 分页查询当前教师的学生列表
     */
    IPage<TeacherStudentListVO> pageStudents(TeacherStudentQueryDTO dto);

    /**
     * 查询学生详情（姓名 + 档案）
     */
    TeacherStudentVO getStudent(Long studentId);

    /**
     * 更新学生档案 / 改名（省份、选科沿用锁定规则）
     */
    void updateStudent(Long studentId, TeacherStudentUpdateDTO dto);

    /**
     * 物理删除学生，并连带物理清空其志愿表（plan + 快照）
     */
    void deleteStudent(Long studentId);

    /**
     * 校验学生归属当前教师并返回学生实体（供教师志愿表服务复用）
     *
     * @param studentId 学生ID
     * @return 学生实体；不存在或不属于当前教师时抛异常
     */
    TeacherStudent getOwnedStudent(Long studentId);
}
