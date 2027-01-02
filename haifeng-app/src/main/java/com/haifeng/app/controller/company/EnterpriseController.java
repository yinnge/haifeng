package com.haifeng.app.controller.company;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.company.EnterpriseQueryDTO;
import com.haifeng.app.service.company.EnterpriseService;
import com.haifeng.app.vo.company.EnterpriseBranchVO;
import com.haifeng.app.vo.company.EnterpriseIndustryGroupVO;
import com.haifeng.app.vo.company.EnterpriseListVO;
import com.haifeng.app.vo.company.EnterprisePositionVO;
import com.haifeng.app.vo.company.EnterpriseRecruitmentEventVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireVip;
import com.haifeng.common.response.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * C 端企业管理 - 列表（公开）+ 岗位（登录）+ 关联行业（Pro）
 */
@Validated
@RestController
@RequestMapping("/api/v1/app/enterprise")
@RequiredArgsConstructor
public class EnterpriseController {

    private final EnterpriseService enterpriseService;

    /** 企业分页列表（公开） */
    @GetMapping("/list")
    public R<IPage<EnterpriseListVO>> list(@Valid EnterpriseQueryDTO dto) {
        return R.ok(enterpriseService.page(dto));
    }

    /** 企业详情（公开，按 id 查询） */
    @GetMapping("/{enterpriseId}")
    public R<EnterpriseListVO> detail(@PathVariable @Min(value = 1, message = "ID必须大于0") Long enterpriseId) {
        return R.ok(enterpriseService.detail(enterpriseId));
    }

    /** 企业岗位列表（登录） */
    @RequireLogin
    @GetMapping("/{enterpriseId}/positions")
    public R<List<EnterprisePositionVO>> positions(@PathVariable @Min(value = 1, message = "ID必须大于0") Long enterpriseId) {
        return R.ok(enterpriseService.positions(enterpriseId));
    }

    /** 关联分公司简项（公开，主公司 + 同级分公司，仅 id 与名称） */
    @GetMapping("/{enterpriseId}/branches")
    public R<List<EnterpriseBranchVO>> branches(@PathVariable @Min(value = 1, message = "ID必须大于0") Long enterpriseId) {
        return R.ok(enterpriseService.branches(enterpriseId));
    }

    /** 企业招聘活动列表（公开，状态由前端按时间实时计算） */
    @GetMapping("/{enterpriseId}/events")
    public R<List<EnterpriseRecruitmentEventVO>> events(@PathVariable @Min(value = 1, message = "ID必须大于0") Long enterpriseId) {
        return R.ok(enterpriseService.events(enterpriseId));
    }

    /** 企业 → 行业跳转信息 */
    @RequireVip
    @GetMapping("/industries")
    public R<List<EnterpriseIndustryGroupVO>> industries(@RequestParam @NotEmpty(message = "企业ID列表不能为空") List<@Min(value = 1, message = "ID必须大于0") Long> enterpriseIds) {
        return R.ok(enterpriseService.industriesByEnterpriseIds(enterpriseIds));
    }

    /** 企业类型列表（公开，去重，前端下拉筛选用） */
    @GetMapping("/types")
    public R<List<String>> types() {
        return R.ok(enterpriseService.listTypes());
    }
}
