package com.haifeng.app.controller.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionUniversityGroupMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.GuestArchiveQueryDTO;
import com.haifeng.app.service.algorithm.admission.AdmissionQueryService;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorSearchPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectEvaluationOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectFilterOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupMajorsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityPageVO;
import com.haifeng.app.vo.algorithm.admission.FavoriteGroupsVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.response.R;
import com.haifeng.common.response.ResultCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.InvalidPropertyException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/app/admission")
@RequiredArgsConstructor
public class AdmissionQueryController {

    private final AdmissionQueryService admissionQueryService;

    /**
     * 分页查询专业组（免登录，支持游客模拟填报）。
     * <p>
     * 不带安全系数区间时，仅第一页返回精确 {@code total}，后续页为 {@code -1}；
     * 带安全系数区间时，每页返回精确总数。
     */
    @GetMapping("/group/page")
    public R<IPage<AdmissionGroupPageVO>> pageGroups(@Valid AdmissionGroupQueryDTO dto) {
        return R.ok(admissionQueryService.pageGroups(dto));
    }

    /** 索引超出 Spring 自动扩容范围时会直接抛出绑定异常。 */
    @ExceptionHandler(InvalidPropertyException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleInvalidQueryProperty() {
        return R.fail(ResultCode.BAD_REQUEST.getCode(), "查询参数索引无效");
    }

    /**
     * 分页查询专业明细（免登录，支持游客模拟填报）
     */
    @GetMapping("/major/page")
    public R<IPage<AdmissionMajorPageVO>> pageMajors(@Valid AdmissionMajorQueryDTO dto) {
        return R.ok(admissionQueryService.pageMajors(dto));
    }

    /** 专业优先：沿用专业组筛选条件，跨组按实际招生明细分页（免登录）。 */
    @GetMapping("/major/search/page")
    public R<IPage<AdmissionMajorSearchPageVO>> searchMajors(@Valid AdmissionGroupQueryDTO dto) {
        return R.ok(admissionQueryService.searchMajors(dto));
    }

    /** 院校优先：沿用同一套筛选条件，按院校聚合分页（免登录）。 */
    @GetMapping("/university/page")
    public R<IPage<AdmissionUniversityPageVO>> pageUniversities(@Valid AdmissionGroupQueryDTO dto) {
        return R.ok(admissionQueryService.pageUniversities(dto));
    }

    /** 院校优先：按专业组懒加载专业明细，返回筛选结果与组内其他专业（免登录）。 */
    @GetMapping("/university/group/majors")
    public R<AdmissionUniversityGroupMajorsVO> universityGroupMajors(
            @Valid AdmissionUniversityGroupMajorQueryDTO dto) {
        return R.ok(admissionQueryService.universityGroupMajors(dto));
    }

    /** 档案决定手动必选科目；游客与分页接口采用相同的档案参数。 */
    @GetMapping("/subject-filter-options")
    public R<AdmissionSubjectFilterOptionsVO> subjectFilterOptions(@Valid GuestArchiveQueryDTO dto) {
        return R.ok(admissionQueryService.subjectFilterOptions(dto));
    }

    /** 当前轮次实际存在的院校学科评级，不依赖档案。 */
    @GetMapping("/subject-evaluation-options")
    public R<AdmissionSubjectEvaluationOptionsVO> subjectEvaluationOptions() {
        return R.ok(admissionQueryService.subjectEvaluationOptions());
    }

    /** 只返回有效招生明细中已使用的启用约束，不依赖档案。 */
    @GetMapping("/constraint-filter-options")
    public R<List<AdmissionConstraintOptionVO>> constraintFilterOptions() {
        return R.ok(admissionQueryService.constraintFilterOptions());
    }

    /** 招生类型筛选下拉选项：启用中的字典值，按 sort_order 升序。 */
    @GetMapping("/plan-type-options")
    public R<List<String>> planTypeOptions() {
        return R.ok(admissionQueryService.planTypeOptions());
    }

    /**
     * 查询当前登录用户收藏的专业组（带档案计算的安全系数，按收藏时间倒序）。
     * 免筛选条件；档案以服务端为准，游客参数仅作兜底。需登录。
     */
    @RequireLogin
    @GetMapping("/group/favorites")
    public R<FavoriteGroupsVO> favoriteGroups(@Valid GuestArchiveQueryDTO dto) {
        return R.ok(admissionQueryService.favoriteGroups(dto));
    }

    /**
     * 批量校验专业组是否仍存在于目录（用于清理前端暂存区里指向已删除/已禁用组的孤儿记录）。
     * 全局逻辑删除会自动过滤 is_deleted=true 的记录，因此返回结果只包含当前有效的组。
     * 需登录：暂存区孤儿清理只发生在登录用户的志愿表链路上。
     */
    @RequireLogin
    @GetMapping("/group/exists")
    public R<List<Integer>> listExistingGroupIds(@RequestParam("ids") List<Integer> ids) {
        return R.ok(admissionQueryService.listExistingGroupIds(ids));
    }
}
