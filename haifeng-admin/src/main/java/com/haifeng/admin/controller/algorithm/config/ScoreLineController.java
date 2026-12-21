package com.haifeng.admin.controller.algorithm.config;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.config.ScoreLineAddDTO;
import com.haifeng.admin.dto.algorithm.config.ScoreLineQueryDTO;
import com.haifeng.admin.service.algorithm.config.ScoreLineService;
import com.haifeng.admin.vo.algorithm.config.ScoreLineDetailVO;
import com.haifeng.admin.vo.algorithm.config.ScoreLineListVO;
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
@RequestMapping("/api/v1/admin/algorithm/config/score-line")
@RequiredArgsConstructor
@RequireAdminModule("algo_score_line")
public class ScoreLineController {

    private final ScoreLineService scoreLineService;

    @GetMapping("/page")
    public R<IPage<ScoreLineListVO>> page(@Valid ScoreLineQueryDTO dto) {
        return R.ok(scoreLineService.page(dto));
    }

    @GetMapping("/{id}")
    public R<ScoreLineDetailVO> detail(@PathVariable Long id) {
        return R.ok(scoreLineService.detail(id));
    }

    @PostMapping
    @OperationLog(module = "分数线管理", action = "新增分数线记录")
    public R<Long> add(@Valid @RequestBody ScoreLineAddDTO dto) {
        return R.ok(scoreLineService.add(dto));
    }

    @PutMapping("/{id}")
    @OperationLog(module = "分数线管理", action = "修改分数线记录")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody ScoreLineAddDTO dto) {
        scoreLineService.update(id, dto);
        return R.ok();
    }

    @PutMapping("/{id}/status")
    @OperationLog(module = "分数线管理", action = "启用/禁用分数线记录")
    public R<Void> updateStatus(@PathVariable Long id, @RequestParam Boolean isDeleted) {
        scoreLineService.updateStatus(id, isDeleted);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "分数线管理", action = "删除分数线记录")
    public R<Void> delete(@PathVariable Long id) {
        scoreLineService.delete(id);
        return R.ok();
    }

    @DeleteMapping("/{id}/hard")
    @OperationLog(module = "分数线管理", action = "硬删除分数线记录")
    public R<Void> hardDelete(@PathVariable Long id) {
        scoreLineService.hardDelete(id);
        return R.ok();
    }

    @PostMapping("/batch-delete")
    @OperationLog(module = "分数线管理", action = "批量删除分数线记录")
    public R<Void> batchDelete(@Valid @RequestBody @NotEmpty(message = "请选择要删除的记录")
                               @Size(max = 100, message = "单次删除最多100条") List<Long> ids) {
        scoreLineService.batchDelete(ids);
        return R.ok();
    }

    @PostMapping("/batch-hard-delete")
    @OperationLog(module = "分数线管理", action = "批量硬删除分数线记录")
    public R<Void> batchHardDelete(@Valid @RequestBody @NotEmpty(message = "请选择要删除的记录")
                                   @Size(max = 100, message = "单次删除最多100条") List<Long> ids) {
        scoreLineService.batchHardDelete(ids);
        return R.ok();
    }

    @PostMapping("/import")
    @OperationLog(module = "分数线管理", action = "导入分数线数据")
    public R<ImportResultVO> importData(@RequestParam("file") MultipartFile file) {
        return R.ok(scoreLineService.importData(file));
    }
}
