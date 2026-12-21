package com.haifeng.admin.controller.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.haifeng.admin.dto.algorithm.admission.AdmissionMajorScoreAddDTO;
import com.haifeng.admin.dto.algorithm.admission.AdmissionMajorScoreQueryDTO;
import com.haifeng.admin.service.algorithm.admission.AdmissionMajorScoreService;
import com.haifeng.admin.vo.algorithm.admission.AdmissionMajorScoreDetailVO;
import com.haifeng.admin.vo.algorithm.admission.AdmissionMajorScoreListVO;
import com.haifeng.common.annotation.OperationLog;
import com.haifeng.common.annotation.RequireAdminModule;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/admin/algorithm/admission/major-score")
@RequiredArgsConstructor
@RequireAdminModule("algo_admission_dtl")
public class AdmissionMajorScoreController {

    private final AdmissionMajorScoreService admissionMajorScoreService;

    @GetMapping("/page")
    public R<IPage<AdmissionMajorScoreListVO>> page(@Valid AdmissionMajorScoreQueryDTO dto) {
        return R.ok(admissionMajorScoreService.page(dto));
    }

    @GetMapping("/{id}")
    public R<AdmissionMajorScoreDetailVO> detail(@PathVariable Integer id) {
        return R.ok(admissionMajorScoreService.detail(id));
    }

    @PostMapping
    @OperationLog(module = "专业录取明细管理", action = "新增专业明细")
    public R<Integer> add(@Valid @RequestBody AdmissionMajorScoreAddDTO dto) {
        return R.ok(admissionMajorScoreService.add(dto));
    }

    @PutMapping("/{id}")
    @OperationLog(module = "专业录取明细管理", action = "修改专业明细")
    public R<Void> update(@PathVariable Integer id, @Valid @RequestBody AdmissionMajorScoreAddDTO dto) {
        admissionMajorScoreService.update(id, dto);
        return R.ok();
    }

    @PutMapping("/{id}/status")
    @OperationLog(module = "专业录取明细管理", action = "修改专业明细状态")
    public R<Void> updateStatus(@PathVariable Integer id, @RequestParam Boolean isDeleted) {
        admissionMajorScoreService.updateStatus(id, isDeleted);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "专业录取明细管理", action = "删除专业明细")
    public R<Void> delete(@PathVariable Integer id) {
        admissionMajorScoreService.delete(id);
        return R.ok();
    }

    @PostMapping("/batch")
    @OperationLog(module = "专业录取明细管理", action = "批量删除专业明细")
    public R<Void> batchDelete(@Valid @RequestBody @NotEmpty(message = "ids不能为空") @Size(max = 100) List<Integer> ids) {
        admissionMajorScoreService.batchDelete(ids);
        return R.ok();
    }

    @PostMapping("/batch/hard-delete")
    @OperationLog(module = "专业录取明细管理", action = "批量物理删除专业明细")
    public R<Void> batchHardDelete(@Valid @RequestBody @NotEmpty(message = "ids不能为空") @Size(max = 100) List<Integer> ids) {
        admissionMajorScoreService.batchHardDelete(ids);
        return R.ok();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleInvalidRequestBody(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof JsonMappingException mappingException
                && !mappingException.getPath().isEmpty()
                && "tuition".equals(mappingException.getPath().get(0).getFieldName())) {
            return R.fail(400, AdmissionMajorScoreAddDTO.TUITION_RANGE_MESSAGE);
        }
        return R.fail(400, "请求体格式错误");
    }
}
