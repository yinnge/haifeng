package com.haifeng.app.controller.algorithm;

import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import com.haifeng.app.service.algorithm.GaokaoArchiveService;
import com.haifeng.app.vo.algorithm.*;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 高考档案控制器
 * <p>基础字典/计算类接口（年份、改革模式、位次、批次线）免登录——支持游客填写档案模拟填报；
 * 档案读写（保存/查询本人档案）需登录。
 */
@Validated
@RestController
@RequestMapping("/api/v1/app/gaokao")
@RequiredArgsConstructor
public class GaokaoArchiveController {

    private final GaokaoArchiveService gaokaoArchiveService;

    /**
     * 获取可选年份列表（以系统当前年份为准，返回最近5个年份）
     */
    @GetMapping("/years")
    public R<List<Integer>> getAvailableYears() {
        return R.ok(gaokaoArchiveService.getAvailableYears());
    }

    /**
     * 获取改革模式及可选科目
     *
     * @param province 省份
     * @param year     高考年份
     */
    @GetMapping("/reform-model")
    public R<ReformModelVO> getReformModel(
            @RequestParam @NotBlank(message = "省份不能为空") @Size(max = 30, message = "省份最多30个字符") String province,
            @RequestParam @NotNull(message = "年份不能为空")
            @Min(value = 2020, message = "年份不能早于2020")
            Integer year) {
        return R.ok(gaokaoArchiveService.getReformModel(province, year));
    }

    /**
     * 查询位次
     *
     * @param province    省份
     * @param year        年份
     * @param subjectType 科类（物理类/历史类/理科/文科）
     * @param score       文化分（不含政策性照顾加分）
     * @param policyBonus 政策性照顾加分（可选，默认 0；一分一段表按含加分总分查询）
     */
    @GetMapping("/rank")
    public R<ScoreRankVO> getRank(
            @RequestParam @NotBlank(message = "省份不能为空") @Size(max = 30, message = "省份最多30个字符") String province,
            @RequestParam @NotNull(message = "年份不能为空")
            @Min(value = 2020, message = "年份不能早于2020")
             Integer year,
            @RequestParam @NotBlank(message = "科类不能为空") String subjectType,
            @RequestParam @NotNull(message = "分数不能为空")
            @Min(value = 0, message = "分数不能小于0")
            @Max(value = 1000, message = "分数不合法") Integer score,
            @RequestParam(required = false)
            @Min(value = 0, message = "政策加分不能小于0")
            @Max(value = 50, message = "政策加分不能大于50") Integer policyBonus) {
        return R.ok(gaokaoArchiveService.getRank(province, year, subjectType, score, policyBonus));
    }

    /**
     * 获取批次分数线列表
     *
     * @param province    省份
     * @param year        年份
     * @param subjectType 科类
     */
    @GetMapping("/batch-lines")
    public R<BatchLineListVO> getBatchLines(
            @RequestParam @NotBlank(message = "省份不能为空") @Size(max = 30, message = "省份最多30个字符") String province,
            @RequestParam @NotNull(message = "年份不能为空")
            @Min(value = 2020, message = "年份不能早于2020")
            @Max(value = 2040, message = "年份不能晚于2040") Integer year,
            @RequestParam @NotBlank(message = "科类不能为空") String subjectType) {
        return R.ok(gaokaoArchiveService.getBatchLines(province, year, subjectType));
    }

    /**
     * 保存高考档案（新增或更新，需登录）
     */
    @RequireLogin
    @PostMapping("/archive")
    public R<Long> saveArchive(@Valid @RequestBody GaokaoArchiveSaveDTO dto) {
        Long archiveId = gaokaoArchiveService.saveArchive(dto);
        return R.ok(archiveId);
    }

    /**
     * 获取当前用户的高考档案（需登录）
     */
    @RequireLogin
    @GetMapping("/archive")
    public R<GaokaoArchiveVO> getMyArchive() {
        return R.ok(gaokaoArchiveService.getMyArchive());
    }
}
