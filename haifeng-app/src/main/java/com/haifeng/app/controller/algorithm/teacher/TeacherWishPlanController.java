package com.haifeng.app.controller.algorithm.teacher;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.wish.WishPlanAddMajorsDTO;
import com.haifeng.app.service.algorithm.teacher.TeacherWishPlanService;
import com.haifeng.app.vo.algorithm.teacher.TeacherSelectionMapVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanExportFileVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanGroupVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanListVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanMajorVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireTeacher;
import com.haifeng.common.annotation.RequireVip;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 教师代填志愿表（仅老师身份可访问；导出需 VIP）
 */
@Validated
@RestController
@RequestMapping("/api/v1/app/teacher/students")
@RequiredArgsConstructor
@RequireLogin
@RequireTeacher
public class TeacherWishPlanController {

    private final TeacherWishPlanService teacherWishPlanService;

    /** 给指定学生添加专业到志愿表（以学生档案计算安全系数） */
    @PostMapping("/{studentId}/majors")
    public R<WishPlanListVO> addMajors(@PathVariable @Min(1) Long studentId,
                                       @Valid @RequestBody WishPlanAddMajorsDTO dto) {
        return R.ok(teacherWishPlanService.addMajors(studentId, dto));
    }

    /** 学生已选专业集合（回显选中态） */
    @GetMapping("/{studentId}/selection-map")
    public R<List<TeacherSelectionMapVO>> selectionMap(@PathVariable @Min(1) Long studentId) {
        return R.ok(teacherWishPlanService.selectionMap(studentId));
    }

    /** 重新填报：清空学生已选专业（档案保留） */
    @PostMapping("/{studentId}/refill")
    public R<Void> refill(@PathVariable @Min(1) Long studentId) {
        teacherWishPlanService.refill(studentId);
        return R.ok();
    }

    /** 分页查询学生志愿表的专业组 */
    @GetMapping("/{studentId}/plan/groups")
    public R<IPage<WishPlanGroupVO>> pageGroups(
            @PathVariable @Min(1) Long studentId,
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) Integer size) {
        return R.ok(teacherWishPlanService.pageGroups(studentId, page, size));
    }

    /** 分页查询学生志愿表某专业组的专业明细 */
    @GetMapping("/{studentId}/plan/groups/{groupSnapshotId}/majors")
    public R<IPage<WishPlanMajorVO>> pageMajors(
            @PathVariable @Min(1) Long studentId,
            @PathVariable @Min(1) Integer groupSnapshotId,
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) Integer size) {
        return R.ok(teacherWishPlanService.pageMajors(studentId, groupSnapshotId, page, size));
    }

    /** 生成学生志愿表导出文件（VIP） */
    @PostMapping("/{studentId}/export/generate")
    @RequireVip
    public R<WishPlanExportFileVO> generateExportFile(@PathVariable @Min(1) Long studentId,
                                                      @RequestParam @NotNull @Min(1) Integer planId) {
        return R.ok(teacherWishPlanService.generateExportFile(studentId, planId));
    }

    /** 下载学生志愿表导出文件（VIP） */
    @GetMapping("/{studentId}/export/download")
    @RequireVip
    public ResponseEntity<byte[]> downloadExportFile(@PathVariable @Min(1) Long studentId,
                                                     @RequestParam @NotNull @Min(1) Integer planId,
                                                     @RequestParam @NotBlank String file) {
        byte[] content = teacherWishPlanService.readExportFile(studentId, planId, file);
        String encodedFileName = URLEncoder.encode(file, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }
}
