package com.haifeng.admin.controller.company;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventAddDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventBatchDeleteDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventQueryDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventUpdateDTO;
import com.haifeng.admin.service.company.EnterpriseRecruitmentEventService;
import com.haifeng.admin.vo.company.EnterpriseRecruitmentEventVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.haifeng.common.annotation.OperationLog;
import com.haifeng.common.annotation.RequireAdminModule;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 企业招聘活动 Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/admin/company/recruitment-event")
@RequiredArgsConstructor
@RequireAdminModule("company_event")
public class EnterpriseRecruitmentEventController {

    private final EnterpriseRecruitmentEventService eventService;

    @GetMapping("/list")
    public R<IPage<EnterpriseRecruitmentEventVO>> list(@Valid EnterpriseRecruitmentEventQueryDTO dto) {
        return R.ok(eventService.page(dto));
    }

    @GetMapping("/{id}")
    @OperationLog(module = "企业管理", action = "查询招聘活动详情")
    public R<EnterpriseRecruitmentEventVO> detail(@PathVariable Long id) {
        return R.ok(eventService.detail(id));
    }

    @PostMapping
    @OperationLog(module = "企业管理", action = "新增招聘活动")
    public R<Long> add(@Valid @RequestBody EnterpriseRecruitmentEventAddDTO dto) {
        return R.ok(eventService.add(dto));
    }

    @PutMapping("/{id}")
    @OperationLog(module = "企业管理", action = "修改招聘活动")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody EnterpriseRecruitmentEventUpdateDTO dto) {
        eventService.update(id, dto);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "企业管理", action = "删除招聘活动")
    public R<Void> delete(@PathVariable Long id) {
        eventService.delete(id);
        return R.ok();
    }

    @PostMapping("/batch/delete")
    @OperationLog(module = "企业管理", action = "批量删除招聘活动")
    public R<Void> batchDelete(@Valid @RequestBody EnterpriseRecruitmentEventBatchDeleteDTO dto) {
        eventService.batchDelete(dto.getIds());
        return R.ok();
    }

    /**
     * 导入招聘活动（Sheet：招聘活动，单次上限 3000 行，按企业名称关联企业）
     */
    @PostMapping("/import")
    @OperationLog(module = "企业管理", action = "导入招聘活动")
    public R<ImportResultVO> importEvents(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return R.fail(400, "请上传文件");
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.endsWith(".xlsx")) {
            return R.fail(400, "仅支持 .xlsx 格式文件");
        }
        return R.ok(eventService.importEvents(file));
    }
}
