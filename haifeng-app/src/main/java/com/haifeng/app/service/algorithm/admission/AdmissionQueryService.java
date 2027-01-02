package com.haifeng.app.service.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.AdmissionUniversityGroupMajorQueryDTO;
import com.haifeng.app.dto.algorithm.admission.GuestArchiveQueryDTO;
import com.haifeng.app.vo.algorithm.admission.AdmissionConstraintOptionVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionGroupPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorSearchPageVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectEvaluationOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectFilterOptionsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityGroupMajorsVO;
import com.haifeng.app.vo.algorithm.admission.AdmissionUniversityPageVO;
import com.haifeng.app.vo.algorithm.admission.FavoriteGroupsVO;

import java.util.List;

public interface AdmissionQueryService {

    /**
     * 分页查询专业组
     */
    IPage<AdmissionGroupPageVO> pageGroups(AdmissionGroupQueryDTO dto);

    /**
     * 分页查询专业明细
     */
    IPage<AdmissionMajorPageVO> pageMajors(AdmissionMajorQueryDTO dto);

    /** 专业优先：跨专业组按招生明细分页。 */
    IPage<AdmissionMajorSearchPageVO> searchMajors(AdmissionGroupQueryDTO dto);

    /** 院校优先：按院校聚合分页，仅返回当前筛选命中的专业组。 */
    IPage<AdmissionUniversityPageVO> pageUniversities(AdmissionGroupQueryDTO dto);

    /** 院校优先：按专业组懒加载组内专业明细，并拆分筛选结果/组内其他专业。 */
    AdmissionUniversityGroupMajorsVO universityGroupMajors(AdmissionUniversityGroupMajorQueryDTO dto);

    AdmissionSubjectFilterOptionsVO subjectFilterOptions(GuestArchiveQueryDTO dto);

    AdmissionSubjectEvaluationOptionsVO subjectEvaluationOptions();

    List<AdmissionConstraintOptionVO> constraintFilterOptions();

    /** 招生类型筛选下拉选项：启用中的字典值，按 sort_order 升序。 */
    List<String> planTypeOptions();

    /**
     * 批量校验专业组是否仍存在于目录，返回仍有效的组 id 列表。
     */
    List<Integer> listExistingGroupIds(List<Integer> ids);

    /**
     * 查询当前登录用户收藏的专业组，复用档案计算安全系数后返回完整 VO。
     * 集合来自 t_member_favorite（targetType=admission_group），按收藏时间倒序；
     * 已下架/删除的组不再出现在 groups，其收藏 id 通过 invalidIds 返回供前端提示清理。需登录。
     */
    FavoriteGroupsVO favoriteGroups(GuestArchiveQueryDTO dto);
}
