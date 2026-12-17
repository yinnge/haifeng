package com.haifeng.app.controller.major;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.major.MajorListQueryDTO;
import com.haifeng.app.dto.major.MajorOptionQueryDTO;
import com.haifeng.app.dto.major.MajorRankingQueryDTO;
import com.haifeng.app.service.major.MajorService;
import com.haifeng.app.vo.major.CompetitionBriefVO;
import com.haifeng.app.vo.major.MajorBriefVO;
import com.haifeng.app.vo.major.MajorCategoryStatVO;
import com.haifeng.app.vo.major.MajorDetailVO;
import com.haifeng.app.vo.major.MajorListVO;
import com.haifeng.app.vo.major.MajorOptionVO;
import com.haifeng.app.vo.major.PostgradMajorDirectionBriefVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireVip;
import com.haifeng.common.dto.common.BasePageQueryDTO;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * C 端专业管理（spec 任务1）
 * 接口1/3 公开，接口2 需登录，接口4 需 Pro
 * 新增：任务1接口1（关联查询）需 Pro
 *
 * <p>专业类型（majorType）共三种，与 t_major.major_type 一致：本科 / 专科 / 职业本科。
 * /list 与 /degree-awarded/options 为动态等值过滤，三值均可查询；
 * /category-stats 与 /options 走考研目录白名单（本科 / 职业本科），专科不在其口径内。
 */
@Validated
@RestController
@RequestMapping("/api/v1/app/major")
@RequiredArgsConstructor
public class MajorController {

    private final MajorService majorService;

    /** 任务1接口1：专业列表（公开） */
    @GetMapping("/list")
    public R<IPage<MajorListVO>> list(@Valid MajorListQueryDTO dto) {
        return R.ok(majorService.page(dto));
    }

    /** 任务1接口2：专业详情（登录） */
    @RequireLogin
    @GetMapping("/{majorId}/detail")
    public R<MajorDetailVO> detail(@PathVariable @Min(value = 1, message = "ID必须大于0") Long majorId) {
        return R.ok(majorService.detail(majorId));
    }

    /** 授予学位候选值（公开）：入参与 /list 完全一致，按同一筛选结果集去重返回 */
    @GetMapping("/degree-awarded/options")
    public R<List<String>> degreeAwardedOptions(@Valid MajorListQueryDTO dto) {
        return R.ok(majorService.listDegreeAwardedOptions(dto));
    }

    /** 按 major_category 分组统计（公开，可指定专业类型）。 */
    @GetMapping("/category-stats")
    public R<List<MajorCategoryStatVO>> categoryStats(
            @RequestParam(name = "majorType", required = false) String majorType) {
        return R.ok(majorService.categoryStats(majorType));
    }

    /** 专业目录候选项（公开，按类别和/或名称关键词筛选，不分页）。 */
    @GetMapping("/options")
    public R<List<MajorOptionVO>> options(@Valid MajorOptionQueryDTO dto) {
        return R.ok(majorService.listOptions(dto));
    }

    /** 任务1接口4：薪资/就业排行 */
    @RequireVip
    @GetMapping("/ranking")
    public R<IPage<MajorListVO>> ranking(@Valid MajorRankingQueryDTO dto) {
        return R.ok(majorService.ranking(dto));
    }

    /** 任务1接口1（关联查询）：本科专业 → 考研方向列表（Pro 及以上） */
    @RequireVip
    @GetMapping("/{majorId}/postgrad-directions")
    public R<IPage<PostgradMajorDirectionBriefVO>> postgradDirections(
            @PathVariable @Min(value = 1, message = "ID必须大于0") Long majorId,
            @Valid BasePageQueryDTO dto) {
        return R.ok(majorService.postgradDirections(majorId, dto));
    }

    /** 任务3接口1：专业 → 关联竞赛列表 */
    @RequireVip
    @GetMapping("/{majorId}/competitions")
    public R<IPage<CompetitionBriefVO>> competitions(
            @PathVariable @Min(value = 1, message = "ID必须大于0") Long majorId,
            @Valid BasePageQueryDTO dto) {
        return R.ok(majorService.competitions(majorId, dto));
    }

    /** 专业简要信息（登录，按名称精确查询；模式同 CityBriefController） */
    @RequireLogin
    @GetMapping("/brief")
    public R<MajorBriefVO> brief(
            @RequestParam @NotBlank(message = "专业名称不能为空") @Size(max = 100, message = "专业名称长度不能超过100") String name) {
        return R.ok(majorService.getBriefByName(name));
    }
}
