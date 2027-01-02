package com.haifeng.admin.service.company;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventAddDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventQueryDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventUpdateDTO;
import com.haifeng.admin.vo.company.EnterpriseRecruitmentEventVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface EnterpriseRecruitmentEventService {

    IPage<EnterpriseRecruitmentEventVO> page(EnterpriseRecruitmentEventQueryDTO dto);

    EnterpriseRecruitmentEventVO detail(Long id);

    Long add(EnterpriseRecruitmentEventAddDTO dto);

    void update(Long id, EnterpriseRecruitmentEventUpdateDTO dto);

    void delete(Long id);

    void batchDelete(List<Long> ids);

    /** xlsx 导入（单次上限 3000 行，按企业名称解析 enterprise_id，补空不覆盖） */
    ImportResultVO importEvents(MultipartFile file);
}
