package com.haifeng.admin.service.algorithm.config;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchAddDTO;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchQueryDTO;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchDetailVO;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface GaokaoBatchService {
    IPage<GaokaoBatchListVO> page(GaokaoBatchQueryDTO dto);
    GaokaoBatchDetailVO detail(Long id);
    Long add(GaokaoBatchAddDTO dto);
    void update(Long id, GaokaoBatchAddDTO dto);
    void delete(Long id);
    void hardDelete(Long id);
    void updateStatus(Long id, Boolean isDeleted);
    void batchDelete(List<Long> ids);
    void batchHardDelete(List<Long> ids);
    ImportResultVO importData(MultipartFile file);
}
