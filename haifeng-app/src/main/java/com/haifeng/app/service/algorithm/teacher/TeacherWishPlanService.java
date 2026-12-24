package com.haifeng.app.service.algorithm.teacher;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.wish.WishPlanAddMajorsDTO;
import com.haifeng.app.vo.algorithm.teacher.TeacherSelectionMapVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanExportFileVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanGroupVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanListVO;
import com.haifeng.app.vo.algorithm.wish.WishPlanMajorVO;

import java.util.List;

/**
 * 教师代填志愿表服务
 * <p>以「学生」为操作对象，复用普通会员志愿表服务（加专业/分页/导出）与安全系数计算，
 * 用学生档案代替教师本人档案。
 */
public interface TeacherWishPlanService {

    /**
     * 教师给指定学生添加专业到志愿表（以学生档案计算安全系数）
     */
    WishPlanListVO addMajors(Long studentId, WishPlanAddMajorsDTO dto);

    /**
     * 学生已选专业集合（回显：前端在专业组查询页标记选中态）
     */
    List<TeacherSelectionMapVO> selectionMap(Long studentId);

    /**
     * 重新填报：物理清空该学生已选专业（删快照 + plan），档案保留
     */
    void refill(Long studentId);

    /**
     * 分页查询学生志愿表的专业组
     */
    IPage<WishPlanGroupVO> pageGroups(Long studentId, Integer page, Integer size);

    /**
     * 分页查询学生志愿表某专业组的专业明细
     */
    IPage<WishPlanMajorVO> pageMajors(Long studentId, Integer groupSnapshotId, Integer page, Integer size);

    /**
     * 生成学生志愿表导出文件（VIP）
     */
    WishPlanExportFileVO generateExportFile(Long studentId, Integer planId);

    /**
     * 读取学生志愿表导出文件（VIP）
     */
    byte[] readExportFile(Long studentId, Integer planId, String fileName);
}
