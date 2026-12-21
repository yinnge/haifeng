package com.haifeng.admin.controller.algorithm.config;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchAddDTO;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchQueryDTO;
import com.haifeng.admin.service.algorithm.config.GaokaoBatchService;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchDetailVO;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.haifeng.common.annotation.OperationLog;
import com.haifeng.common.annotation.RequireAdminModule;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/admin/algorithm/config/batch")
@RequiredArgsConstructor
@RequireAdminModule("algo_score_batch")
public class GaokaoBatchController {

    private final GaokaoBatchService gaokaoBatchService;

    @GetMapping("/page")
    public R<IPage<GaokaoBatchListVO>> page(@Valid GaokaoBatchQueryDTO dto) {
        return R.ok(gaokaoBatchService.page(dto));
    }

    @GetMapping("/{id}")
    public R<GaokaoBatchDetailVO> detail(@PathVariable Long id) {
        return R.ok(gaokaoBatchService.detail(id));
    }

    @PostMapping
    @OperationLog(module = "批次字典管理", action = "新增批次记录")
    public R<Long> add(@Valid @RequestBody GaokaoBatchAddDTO dto) {
        return R.ok(gaokaoBatchService.add(dto));
    }

    @PutMapping("/{id}")
    @OperationLog(module = "批次字典管理", action = "修改批次记录")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody GaokaoBatchAddDTO dto) {
        gaokaoBatchService.update(id, dto);
        return R.ok();
    }

    @PutMapping("/{id}/status")
    @OperationLog(module = "批次字典管理", action = "启用/禁用批次记录")
    public R<Void> updateStatus(@PathVariable Long id, @RequestParam Boolean isDeleted) {
        gaokaoBatchService.updateStatus(id, isDeleted);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "批次字典管理", action = "删除批次记录")
    public R<Void> delete(@PathVariable Long id) {
        gaokaoBatchService.delete(id);
        return R.ok();
    }

    @DeleteMapping("/{id}/hard")
    @OperationLog(module = "批次字典管理", action = "硬删除批次记录")
    public R<Void> hardDelete(@PathVariable Long id) {
        gaokaoBatchService.hardDelete(id);
        return R.ok();
    }

    @PostMapping("/batch-delete")
    @OperationLog(module = "批次字典管理", action = "批量删除批次记录")
    public R<Void> batchDelete(@Valid @RequestBody @NotEmpty(message = "请选择要删除的记录")
                               @Size(max = 100, message = "单次删除最多100条") List<Long> ids) {
        gaokaoBatchService.batchDelete(ids);
        return R.ok();
    }

    @PostMapping("/batch-hard-delete")
    @OperationLog(module = "批次字典管理", action = "批量硬删除批次记录")
    public R<Void> batchHardDelete(@Valid @RequestBody @NotEmpty(message = "请选择要删除的记录")
                                   @Size(max = 100, message = "单次删除最多100条") List<Long> ids) {
        gaokaoBatchService.batchHardDelete(ids);
        return R.ok();
    }

    @PostMapping("/import")
    @OperationLog(module = "批次字典管理", action = "导入批次数据")
    public R<ImportResultVO> importData(@RequestParam("file") MultipartFile file) {
        return R.ok(gaokaoBatchService.importData(file));
    }
}
