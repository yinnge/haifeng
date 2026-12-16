package com.haifeng.app.service.major;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.major.MajorListQueryDTO;
import com.haifeng.app.dto.major.MajorOptionQueryDTO;
import com.haifeng.app.dto.major.MajorRankingQueryDTO;
import com.haifeng.app.vo.major.CompetitionBriefVO;
import com.haifeng.app.vo.major.MajorBriefVO;
import com.haifeng.app.vo.major.MajorCategoryStatVO;
import com.haifeng.app.vo.major.MajorDetailVO;
import com.haifeng.app.vo.major.MajorListVO;
import com.haifeng.app.vo.major.MajorOptionVO;
import com.haifeng.app.vo.major.PostgradMajorDirectionBriefVO;
import com.haifeng.common.dto.common.BasePageQueryDTO;

import java.util.List;

public interface MajorService {

    /** 任务1接口1：专业列表（公开） */
    IPage<MajorListVO> page(MajorListQueryDTO dto);

    /** 授予学位候选值（公开）：与 /list 同筛选条件，跨全量匹配记录去重后返回，供前端下拉联动 */
    List<String> listDegreeAwardedOptions(MajorListQueryDTO dto);

    /** 任务1接口2：专业详情（登录） */
    MajorDetailVO detail(Long majorId);

    /** 按 major_category 分组统计（公开）；不传类型时保持原统计口径。 */
    List<MajorCategoryStatVO> categoryStats(String majorType);

    /** 专业目录候选项（公开），按类别和/或名称关键词筛选。 */
    List<MajorOptionVO> listOptions(MajorOptionQueryDTO dto);

    /** 任务1接口4：薪资/就业排行（Pro） */
    IPage<MajorListVO> ranking(MajorRankingQueryDTO dto);

    /** 任务1接口1（关联查询）：本科专业 → 考研方向列表（Pro） */
    IPage<PostgradMajorDirectionBriefVO> postgradDirections(Long majorId, BasePageQueryDTO dto);

    /** 任务3接口1：专业 → 关联竞赛列表（Pro 及以上） */
    IPage<CompetitionBriefVO> competitions(Long majorId, BasePageQueryDTO dto);

    /** 任务4接口1：按专业名称精确查询简要信息（登录，模式同 CityBriefVO） */
    MajorBriefVO getBriefByName(String majorName);
}
