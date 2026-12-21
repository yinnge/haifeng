package com.haifeng.admin.service.algorithm.config;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.admin.dto.algorithm.config.ScoreLineAddDTO;
import com.haifeng.admin.dto.algorithm.config.ScoreLineQueryDTO;
import com.haifeng.admin.vo.algorithm.config.ScoreLineDetailVO;
import com.haifeng.admin.vo.algorithm.config.ScoreLineListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ScoreLineService {
    IPage<ScoreLineListVO> page(ScoreLineQueryDTO dto);
    ScoreLineDetailVO detail(Long id);
    Long add(ScoreLineAddDTO dto);
    void update(Long id, ScoreLineAddDTO dto);
    void delete(Long id);
    void hardDelete(Long id);
    void updateStatus(Long id, Boolean isDeleted);
    void batchDelete(List<Long> ids);
    void batchHardDelete(List<Long> ids);
    ImportResultVO importData(MultipartFile file);
}
