package com.haifeng.admin.service.impl.algorithm.config;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.config.ProvinceReformAddDTO;
import com.haifeng.admin.dto.algorithm.config.ProvinceReformQueryDTO;
import com.haifeng.admin.service.algorithm.config.ProvinceReformService;
import com.haifeng.admin.vo.algorithm.config.ProvinceReformDetailVO;
import com.haifeng.admin.vo.algorithm.config.ProvinceReformListVO;
import com.haifeng.common.entity.algorithm.ProvinceReform;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.ProvinceReformMapper;
import com.haifeng.common.util.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProvinceReformServiceImpl implements ProvinceReformService {

    // common 端的同名类与本模块 ProvinceReformService 接口重名，这里只取常量
    private static final List<String> ALL_ELECTIVE_SUBJECTS =
            com.haifeng.common.service.algorithm.ProvinceReformService.ALL_ELECTIVE_SUBJECTS;
    private static final short DEFAULT_TOTAL_SCORE =
            com.haifeng.common.service.algorithm.ProvinceReformService.DEFAULT_TOTAL_SCORE;

    private final ProvinceReformMapper provinceReformMapper;
    /** common 端带缓存的改革字典查询；本类修改配置后清空它，导入校验立即用上新科目池 */
    private final com.haifeng.common.service.algorithm.ProvinceReformService reformLookup;

    @Override
    public IPage<ProvinceReformListVO> page(ProvinceReformQueryDTO dto) {
        Page<ProvinceReform> page = new Page<>(dto.getPage(), dto.getSize());

        Map<String, Object> params = new HashMap<>();
        params.put("isDeleted", dto.getIsDeleted());

        IPage<ProvinceReform> resultPage = provinceReformMapper.selectPageCustom(page, params);
        return resultPage.convert(this::convertToListVO);
    }

    @Override
    public ProvinceReformDetailVO detail(Long id) {
        ProvinceReform entity = provinceReformMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "省份改革配置不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(ProvinceReformAddDTO dto) {
        List<String> subjectPool = normalizeSubjectPool(dto.getSubjectPool());
        Long deletedId = provinceReformMapper.selectDeletedIdByProvince(dto.getProvince());
        if (deletedId != null) {
            ProvinceReform deleted = provinceReformMapper.selectByIdIgnoreDeleted(deletedId);
            deleted.setIsDeleted(false);
            deleted.setReformYear(dto.getReformYear());
            deleted.setReformModel(dto.getReformModel());
            applyScoreAndPool(deleted, dto, subjectPool);
            provinceReformMapper.updateById(deleted);
            reformLookup.evictCache();
            log.info("恢复省份改革配置，id={}, province={}", deletedId, dto.getProvince());
            return deletedId;
        }

        Long existingId = provinceReformMapper.selectIdByProvince(dto.getProvince());
        if (existingId != null) {
            throw new BusinessException(400, "省份「" + dto.getProvince() + "」的配置已存在，请勿重复添加");
        }

        ProvinceReform entity = ProvinceReform.builder()
                .id(SnowflakeIdGenerator.nextId())
                .province(dto.getProvince())
                .reformYear(dto.getReformYear())
                .reformModel(dto.getReformModel())
                .totalScore(dto.getTotalScore() != null ? dto.getTotalScore() : DEFAULT_TOTAL_SCORE)
                .scoreStandardized(Boolean.TRUE.equals(dto.getScoreStandardized()))
                .subjectPool(subjectPool)
                .isDeleted(false)
                .build();

        provinceReformMapper.insert(entity);
        reformLookup.evictCache();
        log.info("新增省份改革配置，province={}", dto.getProvince());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ProvinceReformAddDTO dto) {
        ProvinceReform existing = provinceReformMapper.selectByIdCustom(id);
        if (existing == null) {
            throw new BusinessException(404, "省份改革配置不存在");
        }

        Long existingId = provinceReformMapper.selectIdByProvince(dto.getProvince());
        if (existingId != null && !existingId.equals(id)) {
            throw new BusinessException(400, "省份「" + dto.getProvince() + "」的配置已存在，请勿重复添加");
        }

        List<String> subjectPool = normalizeSubjectPool(dto.getSubjectPool());
        existing.setProvince(dto.getProvince());
        existing.setReformYear(dto.getReformYear());
        existing.setReformModel(dto.getReformModel());
        applyScoreAndPool(existing, dto, subjectPool);

        provinceReformMapper.updateById(existing);
        reformLookup.evictCache();
        log.info("修改省份改革配置，id={}, totalScore={}, scoreStandardized={}, subjectPool={}",
                id, existing.getTotalScore(), existing.getScoreStandardized(), existing.getSubjectPool());
    }

    /**
     * 只覆盖请求里显式传入的字段：满分 / 标准分开关不传保持原值；
     * 科目池不传保持原值，传空数组恢复默认六科（存 null）。
     */
    private void applyScoreAndPool(ProvinceReform entity, ProvinceReformAddDTO dto, List<String> subjectPool) {
        if (dto.getTotalScore() != null) {
            entity.setTotalScore(dto.getTotalScore());
        }
        if (dto.getScoreStandardized() != null) {
            entity.setScoreStandardized(dto.getScoreStandardized());
        }
        if (dto.getSubjectPool() != null) {
            entity.setSubjectPool(subjectPool);
        }
    }

    /**
     * 校验并规范化科目池：只能来自七门选考科目、不能重复、至少 3 门。
     * null / 空数组 → null（默认六科）。
     */
    private List<String> normalizeSubjectPool(List<String> pool) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        List<String> normalized = pool.stream().map(String::trim).distinct().toList();
        List<String> invalid = normalized.stream()
                .filter(subject -> !ALL_ELECTIVE_SUBJECTS.contains(subject))
                .toList();
        if (!invalid.isEmpty()) {
            throw new BusinessException(400, "选考科目池包含不支持的科目：" + String.join("、", invalid)
                    + "，只允许：" + String.join("/", ALL_ELECTIVE_SUBJECTS));
        }
        if (normalized.size() < 3) {
            throw new BusinessException(400, "选考科目池至少需要3门科目");
        }
        return normalized;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ProvinceReform entity = provinceReformMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "省份改革配置不存在");
        }
        provinceReformMapper.deleteById(id);
        reformLookup.evictCache();
        log.info("删除省份改革配置，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        provinceReformMapper.batchSoftDelete(ids);
        reformLookup.evictCache();
        log.info("批量删除省份改革配置，count={}", ids.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Boolean isDeleted) {
        ProvinceReform entity = provinceReformMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "省份改革配置不存在");
        }
        provinceReformMapper.updateIsDeletedById(id, isDeleted);
        reformLookup.evictCache();
        log.info("更新省份改革配置状态，id={}, isDeleted={}", id, isDeleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchStatus(List<Long> ids, Boolean isDeleted) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要操作的记录");
        }
        provinceReformMapper.batchUpdateStatus(ids, isDeleted);
        reformLookup.evictCache();
        log.info("批量更新省份改革配置状态，count={}, isDeleted={}", ids.size(), isDeleted);
    }

    private ProvinceReformListVO convertToListVO(ProvinceReform entity) {
        ProvinceReformListVO vo = new ProvinceReformListVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setReformYear(entity.getReformYear());
        vo.setReformModel(entity.getReformModel());
        vo.setTotalScore(entity.getTotalScore());
        vo.setScoreStandardized(entity.getScoreStandardized());
        vo.setSubjectPool(entity.getSubjectPool());
        vo.setIsDeleted(entity.getIsDeleted());
        return vo;
    }

    private ProvinceReformDetailVO convertToDetailVO(ProvinceReform entity) {
        ProvinceReformDetailVO vo = new ProvinceReformDetailVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setReformYear(entity.getReformYear());
        vo.setReformModel(entity.getReformModel());
        vo.setTotalScore(entity.getTotalScore());
        vo.setScoreStandardized(entity.getScoreStandardized());
        vo.setSubjectPool(entity.getSubjectPool());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        vo.setVersion(entity.getVersion());
        return vo;
    }
}
