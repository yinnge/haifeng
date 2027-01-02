package com.haifeng.admin.service.algorithm.admission;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupAddDTO;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupDetailVO;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface AdmissionGroupService {
    IPage<AdmissionGroupListVO> page(AdmissionGroupQueryDTO dto);
    AdmissionGroupDetailVO detail(Integer id);
    Integer add(AdmissionGroupAddDTO dto);
    /** 更新专业组；若约束条件变化，级联同步到该组所有专业明细（追加缺失约束，按 code 去重），返回被更新的明细条数 */
    int update(Integer id, AdmissionGroupAddDTO dto);
    void updateStatus(Integer id, Boolean isDeleted);
    void delete(Integer id);
    void batchDelete(List<Integer> ids);
    void batchHardDelete(List<Integer> ids);
    /** 清空全部专业组与专业明细（物理 TRUNCATE，重置自增序列）；志愿表存快照不受影响 */
    void clearAll();
    ImportResultVO importData(MultipartFile file);
    /** 仅校验上传文件是否合法，不写库；返回错误描述，校验通过返回 null */
    String preValidate(MultipartFile file);
    Integer recalcAll();
}
