package com.haifeng.admin.service.impl.algorithm.config;

import com.haifeng.admin.dto.algorithm.config.GaokaoConfigUpdateDTO;
import com.haifeng.admin.service.algorithm.config.GaokaoConfigService;
import com.haifeng.admin.vo.algorithm.config.GaokaoConfigDetailVO;
import com.haifeng.common.entity.algorithm.GaokaoConfig;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.GaokaoConfigMapper;
import com.haifeng.common.service.algorithm.config.GaokaoConfigCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class GaokaoConfigServiceImpl implements GaokaoConfigService {

    private final GaokaoConfigMapper gaokaoConfigMapper;
    private final GaokaoConfigCache gaokaoConfigCache;

    @Override
    public GaokaoConfigDetailVO getCurrent() {
        GaokaoConfig entity = gaokaoConfigMapper.selectSingleton();
        if (entity == null) {
            throw new BusinessException(404, "高考算法全局配置不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(GaokaoConfigUpdateDTO dto) {
        GaokaoConfig entity = gaokaoConfigMapper.selectSingleton();
        if (entity == null) {
            entity = GaokaoConfig.builder()
                    .id((short) 1)
                    .build();
        }

        entity.setDefaultDensityK(dto.getDefaultDensityK());
        entity.setDefaultLineSteepness(dto.getDefaultLineSteepness());
        entity.setDefaultRankSteepness(dto.getDefaultRankSteepness());
        entity.setNewGaokaoLineWeight(dto.getNewGaokaoLineWeight());
        entity.setNewGaokaoRankWeight(dto.getNewGaokaoRankWeight());
        entity.setOldGaokaoLineWeight(dto.getOldGaokaoLineWeight());
        entity.setOldGaokaoRankWeight(dto.getOldGaokaoRankWeight());
        entity.setWeightSoftGroup(dto.getWeightSoftGroup());
        entity.setWeightSoftBoth(dto.getWeightSoftBoth());
        entity.setYearWeights(dto.getYearWeights());
        // 新增的兜底参数：老版后台表单不会提交，未传时保留库中原值，避免被清空
        if (dto.getAvgRankFallbackFactor() != null) {
            entity.setAvgRankFallbackFactor(dto.getAvgRankFallbackFactor());
        }
        if (dto.getMinEvidenceCoverage() != null) {
            entity.setMinEvidenceCoverage(dto.getMinEvidenceCoverage());
        }
        if (dto.getCompletenessFloor() != null) {
            entity.setCompletenessFloor(dto.getCompletenessFloor());
        }
        if (dto.getQualityPullCap() != null) {
            entity.setQualityPullCap(dto.getQualityPullCap());
        }
        if (dto.getLineStalenessDecay() != null) {
            entity.setLineStalenessDecay(dto.getLineStalenessDecay());
        }
        if (dto.getLineStalenessFloor() != null) {
            entity.setLineStalenessFloor(dto.getLineStalenessFloor());
        }

        if (entity.getCreatedAt() == null) {
            gaokaoConfigMapper.insert(entity);
        } else {
            int rows = gaokaoConfigMapper.updateById(entity);
            if (rows == 0) {
                throw new OptimisticLockingFailureException("配置已被其他管理员修改，请刷新后重试");
            }
        }
        // 配置被安全系数计算缓存，改完必须立刻失效，否则最坏要等 TTL 才生效
        gaokaoConfigCache.evict();
        log.info("修改高考算法全局配置");
    }

    private GaokaoConfigDetailVO convertToDetailVO(GaokaoConfig entity) {
        GaokaoConfigDetailVO vo = new GaokaoConfigDetailVO();
        vo.setDefaultDensityK(entity.getDefaultDensityK());
        vo.setDefaultLineSteepness(entity.getDefaultLineSteepness());
        vo.setDefaultRankSteepness(entity.getDefaultRankSteepness());
        vo.setNewGaokaoLineWeight(entity.getNewGaokaoLineWeight());
        vo.setNewGaokaoRankWeight(entity.getNewGaokaoRankWeight());
        vo.setOldGaokaoLineWeight(entity.getOldGaokaoLineWeight());
        vo.setOldGaokaoRankWeight(entity.getOldGaokaoRankWeight());
        vo.setWeightSoftGroup(entity.getWeightSoftGroup());
        vo.setWeightSoftBoth(entity.getWeightSoftBoth());
        vo.setYearWeights(entity.getYearWeights());
        vo.setAvgRankFallbackFactor(entity.getAvgRankFallbackFactor());
        vo.setMinEvidenceCoverage(entity.getMinEvidenceCoverage());
        vo.setCompletenessFloor(entity.getCompletenessFloor());
        vo.setQualityPullCap(entity.getQualityPullCap());
        vo.setLineStalenessDecay(entity.getLineStalenessDecay());
        vo.setLineStalenessFloor(entity.getLineStalenessFloor());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        vo.setVersion(entity.getVersion());
        return vo;
    }
}
