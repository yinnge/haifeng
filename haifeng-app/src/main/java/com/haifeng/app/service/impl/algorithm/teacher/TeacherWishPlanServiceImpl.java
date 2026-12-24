package com.haifeng.app.service.impl.algorithm.teacher;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.wish.WishPlanAddMajorsDTO;
import com.haifeng.app.service.algorithm.teacher.TeacherStudentService;
import com.haifeng.app.service.algorithm.teacher.TeacherWishPlanService;
import com.haifeng.app.service.algorithm.wish.WishPlanService;
import com.haifeng.app.vo.algorithm.teacher.TeacherSelectionMapVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanExportFileVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanGroupVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanListVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanMajorVO;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.algorithm.teacher.TeacherStudent;
import com.haifeng.common.entity.algorithm.wish.WishGroupSnapshot;
import com.haifeng.common.entity.algorithm.wish.WishMajorSnapshot;
import com.haifeng.common.entity.algorithm.wish.WishPlan;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.wish.WishGroupSnapshotMapper;
import com.haifeng.common.mapper.algorithm.wish.WishMajorSnapshotMapper;
import com.haifeng.common.mapper.algorithm.wish.WishPlanMapper;
import com.haifeng.common.response.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 教师代填志愿表服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeacherWishPlanServiceImpl implements TeacherWishPlanService {

    private final TeacherStudentService teacherStudentService;
    private final WishPlanService wishPlanService;
    private final WishPlanMapper wishPlanMapper;
    private final WishGroupSnapshotMapper wishGroupSnapshotMapper;
    private final WishMajorSnapshotMapper wishMajorSnapshotMapper;

    @Override
    public WishPlanListVO addMajors(Long studentId, WishPlanAddMajorsDTO dto) {
        TeacherStudent student = teacherStudentService.getOwnedStudent(studentId);
        MemberGaokao gaokao = toMemberGaokao(student);

        // 新建方案时默认以学生姓名命名
        String planName = StringUtils.hasText(dto.getPlanName()) ? dto.getPlanName() : student.getName();

        return wishPlanService.addMajorsFor(
                student.getTeacherId(), gaokao, dto.getPlanId(), planName,
                dto.getGroupId(), dto.getMajorCodes(), dto.getMajorIds(), studentId);
    }

    @Override
    public List<TeacherSelectionMapVO> selectionMap(Long studentId) {
        teacherStudentService.getOwnedStudent(studentId);
        Integer planId = findPlanId(studentId);
        if (planId == null) {
            return Collections.emptyList();
        }

        List<WishGroupSnapshot> groups = wishGroupSnapshotMapper.selectList(
                new LambdaQueryWrapper<WishGroupSnapshot>()
                        .eq(WishGroupSnapshot::getPlanId, planId)
                        .orderByAsc(WishGroupSnapshot::getGroupSortOrder));
        if (groups.isEmpty()) {
            return Collections.emptyList();
        }

        List<WishMajorSnapshot> allMajors = wishMajorSnapshotMapper.selectList(
                new LambdaQueryWrapper<WishMajorSnapshot>()
                        .eq(WishMajorSnapshot::getPlanId, planId));
        java.util.Map<Integer, List<WishMajorSnapshot>> majorsByGroup = allMajors.stream()
                .collect(Collectors.groupingBy(WishMajorSnapshot::getGroupSnapshotId));

        List<TeacherSelectionMapVO> result = new ArrayList<>(groups.size());
        for (WishGroupSnapshot g : groups) {
            List<WishMajorSnapshot> majors = majorsByGroup.getOrDefault(g.getId(), Collections.emptyList());
            result.add(TeacherSelectionMapVO.builder()
                    .groupId(g.getGroupId())
                    .groupName(g.getGroupName())
                    .majorCodes(majors.stream().map(WishMajorSnapshot::getMajorCode).collect(Collectors.toList()))
                    .build());
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refill(Long studentId) {
        teacherStudentService.getOwnedStudent(studentId);
        List<WishPlan> plans = wishPlanMapper.selectList(
                new LambdaQueryWrapper<WishPlan>().eq(WishPlan::getStudentId, studentId));
        for (WishPlan plan : plans) {
            List<WishGroupSnapshot> groups = wishGroupSnapshotMapper.selectList(
                    new LambdaQueryWrapper<WishGroupSnapshot>().eq(WishGroupSnapshot::getPlanId, plan.getId()));
            if (!groups.isEmpty()) {
                List<Integer> groupIds = groups.stream().map(WishGroupSnapshot::getId).collect(Collectors.toList());
                wishMajorSnapshotMapper.delete(
                        new LambdaQueryWrapper<WishMajorSnapshot>().in(WishMajorSnapshot::getGroupSnapshotId, groupIds));
                wishGroupSnapshotMapper.delete(
                        new LambdaQueryWrapper<WishGroupSnapshot>().eq(WishGroupSnapshot::getPlanId, plan.getId()));
            }
            wishPlanMapper.physicalDeleteById(plan.getId());
        }
        log.info("教师重新填报，已清空学生 {} 的志愿表", studentId);
    }

    @Override
    public IPage<WishPlanGroupVO> pageGroups(Long studentId, Integer page, Integer size) {
        teacherStudentService.getOwnedStudent(studentId);
        Integer planId = findPlanId(studentId);
        if (planId == null) {
            return new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size, 0);
        }
        return wishPlanService.pageGroups(planId, page, size);
    }

    @Override
    public IPage<WishPlanMajorVO> pageMajors(Long studentId, Integer groupSnapshotId, Integer page, Integer size) {
        teacherStudentService.getOwnedStudent(studentId);
        Integer planId = findPlanId(studentId);
        if (planId == null) {
            return new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size, 0);
        }
        return wishPlanService.pageMajors(planId, groupSnapshotId, page, size);
    }

    @Override
    public WishPlanExportFileVO generateExportFile(Long studentId, Integer planId) {
        validateStudentPlan(studentId, planId);
        WishPlanExportFileVO vo = wishPlanService.generateExportFile(planId);
        // 重写 downloadUrl 指向教师下载接口（默认指向普通会员 wish-plan 下载）
        String encoded = URLEncoder.encode(vo.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        vo.setDownloadUrl("/api/v1/app/teacher/students/" + studentId
                + "/export/download?planId=" + planId + "&file=" + encoded);
        return vo;
    }

    @Override
    public byte[] readExportFile(Long studentId, Integer planId, String fileName) {
        validateStudentPlan(studentId, planId);
        return wishPlanService.readExportFile(planId, fileName);
    }

    // ==================== 私有方法 ====================

    private Integer findPlanId(Long studentId) {
        List<WishPlan> plans = wishPlanMapper.selectList(
                new LambdaQueryWrapper<WishPlan>()
                        .eq(WishPlan::getStudentId, studentId)
                        .orderByDesc(WishPlan::getCreatedAt)
                        .last("LIMIT 1"));
        return plans.isEmpty() ? null : plans.get(0).getId();
    }

    private void validateStudentPlan(Long studentId, Integer planId) {
        teacherStudentService.getOwnedStudent(studentId);
        WishPlan plan = wishPlanMapper.selectById(planId);
        if (plan == null || Boolean.TRUE.equals(plan.getDeleted()) || !studentId.equals(plan.getStudentId())) {
            throw new BusinessException(ResultCode.WISH_PLAN_NOT_FOUND);
        }
    }

    private MemberGaokao toMemberGaokao(TeacherStudent student) {
        MemberGaokao gaokao = new MemberGaokao();
        BeanUtils.copyProperties(student, gaokao);
        return gaokao;
    }
}
