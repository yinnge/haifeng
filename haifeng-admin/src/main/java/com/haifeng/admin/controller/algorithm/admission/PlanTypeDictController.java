package com.haifeng.admin.controller.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictAddDTO;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictQueryDTO;
import com.haifeng.admin.service.algorithm.admission.PlanTypeDictService;
import com.haifeng.admin.vo.algorithm.admission.PlanTypeDictListVO;
import com.haifeng.common.annotation.OperationLog;
import com.haifeng.common.annotation.RequireAdminModule;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/admin/algorithm/admission/plan-type")
@RequiredArgsConstructor
@RequireAdminModule("algo_admission_plan_type")
public class PlanTypeDictController {

    private final PlanTypeDictService planTypeDictService;

    @GetMapping("/page")
    public R<IPage<PlanTypeDictListVO>> page(@Valid PlanTypeDictQueryDTO dto) {
        return R.ok(planTypeDictService.page(dto));
    }

    @GetMapping("/options")
    public R<List<PlanTypeDictListVO>> options() {
        return R.ok(planTypeDictService.options());
    }

    @GetMapping("/{id}")
    public R<PlanTypeDictListVO> detail(@PathVariable @Min(value = 1, message = "ID必须大于0") Long id) {
        return R.ok(planTypeDictService.detail(id));
    }

    @PostMapping
    @OperationLog(module = "招生类型字典", action = "新增招生类型")
    public R<Void> add(@Valid @RequestBody PlanTypeDictAddDTO dto) {
        planTypeDictService.add(dto);
        return R.ok();
    }

    @PutMapping("/{id}")
    @OperationLog(module = "招生类型字典", action = "修改招生类型")
    public R<Void> update(@PathVariable @Min(value = 1, message = "ID必须大于0") Long id,
                          @Valid @RequestBody PlanTypeDictAddDTO dto) {
        planTypeDictService.update(id, dto);
        return R.ok();
    }

    @PutMapping("/{id}/toggle")
    @OperationLog(module = "招生类型字典", action = "切换招生类型状态")
    public R<Void> toggleActive(@PathVariable @Min(value = 1, message = "ID必须大于0") Long id) {
        planTypeDictService.toggleActive(id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "招生类型字典", action = "删除招生类型")
    public R<Void> delete(@PathVariable @Min(value = 1, message = "ID必须大于0") Long id) {
        planTypeDictService.delete(id);
        return R.ok();
    }
}
