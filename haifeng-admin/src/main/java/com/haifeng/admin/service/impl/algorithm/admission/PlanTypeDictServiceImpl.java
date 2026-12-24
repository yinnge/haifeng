package com.haifeng.admin.service.impl.algorithm.admission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictAddDTO;
import com.haifeng.admin.dto.algorithm.admission.PlanTypeDictQueryDTO;
import com.haifeng.admin.service.algorithm.admission.PlanTypeDictService;
import com.haifeng.admin.vo.algorithm.admission.PlanTypeDictListVO;
import com.haifeng.common.entity.algorithm.PlanTypeDict;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.PlanTypeDictMapper;
import com.haifeng.common.util.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlanTypeDictServiceImpl implements PlanTypeDictService {

    private final PlanTypeDictMapper planTypeDictMapper;
    private final AdmissionGroupMapper admissionGroupMapper;

    @Override
    public IPage<PlanTypeDictListVO> page(PlanTypeDictQueryDTO dto) {
        Page<PlanTypeDict> page = new Page<>(dto.getPage(), dto.getSize());
        LambdaQueryWrapper<PlanTypeDict> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(dto.getPlanType())) {
            wrapper.like(PlanTypeDict::getPlanType, dto.getPlanType().trim());
        }
        if (dto.getIsActive() != null) {
            wrapper.eq(PlanTypeDict::getIsActive, dto.getIsActive());
        }
        wrapper.orderByAsc(PlanTypeDict::getSortOrder).orderByAsc(PlanTypeDict::getId);
        return planTypeDictMapper.selectPage(page, wrapper).convert(this::toVO);
    }

    @Override
    public PlanTypeDictListVO detail(Long id) {
        return toVO(getExisting(id));
    }

    @Override
    public List<PlanTypeDictListVO> options() {
        return planTypeDictMapper.selectList(new LambdaQueryWrapper<PlanTypeDict>()
                        .eq(PlanTypeDict::getIsActive, true)
                        .orderByAsc(PlanTypeDict::getSortOrder)
                        .orderByAsc(PlanTypeDict::getId))
                .stream().map(this::toVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(PlanTypeDictAddDTO dto) {
        String planType = normalize(dto.getPlanType());
        if (planTypeDictMapper.selectCount(new LambdaQueryWrapper<PlanTypeDict>()
                .eq(PlanTypeDict::getPlanType, planType)) > 0) {
            throw new BusinessException(400, "招生类型已存在");
        }
        PlanTypeDict entity = PlanTypeDict.builder()
                .id(SnowflakeIdGenerator.nextId())
                .planType(planType)
                .sortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : 0)
                .isActive(dto.getIsActive() != null ? dto.getIsActive() : true)
                .build();
        planTypeDictMapper.insert(entity);
        log.info("新增招生类型，id={}", entity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, PlanTypeDictAddDTO dto) {
        PlanTypeDict existing = getExisting(id);
        String planType = normalize(dto.getPlanType());
        boolean valueChanged = !existing.getPlanType().equals(planType);
        if (valueChanged) {
            requireNotReferenced(existing.getPlanType(), "招生类型已被专业组引用，禁止修改");
            if (planTypeDictMapper.selectCount(new LambdaQueryWrapper<PlanTypeDict>()
                    .eq(PlanTypeDict::getPlanType, planType)
                    .ne(PlanTypeDict::getId, id)) > 0) {
                throw new BusinessException(400, "招生类型已存在");
            }
        }
        if (Boolean.FALSE.equals(dto.getIsActive())) {
            requireNotReferenced(planType, "招生类型已被专业组引用，禁止停用");
        }
        existing.setPlanType(planType);
        existing.setSortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : existing.getSortOrder());
        existing.setIsActive(dto.getIsActive() != null ? dto.getIsActive() : existing.getIsActive());
        planTypeDictMapper.updateById(existing);
        log.info("修改招生类型，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void toggleActive(Long id) {
        PlanTypeDict existing = getExisting(id);
        if (Boolean.TRUE.equals(existing.getIsActive())) {
            requireNotReferenced(existing.getPlanType(), "招生类型已被专业组引用，禁止停用");
        }
        existing.setIsActive(!Boolean.TRUE.equals(existing.getIsActive()));
        planTypeDictMapper.updateById(existing);
        log.info("切换招生类型状态，id={}, isActive={}", id, existing.getIsActive());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        PlanTypeDict existing = getExisting(id);
        requireNotReferenced(existing.getPlanType(), "招生类型已被专业组引用，禁止删除");
        planTypeDictMapper.deleteById(id);
        log.info("删除招生类型，id={}", id);
    }

    private PlanTypeDict getExisting(Long id) {
        PlanTypeDict existing = planTypeDictMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "招生类型不存在");
        }
        return existing;
    }

    private void requireNotReferenced(String planType, String message) {
        if (planType != null && admissionGroupMapper.countActiveByPlanType(planType) > 0) {
            throw new BusinessException(400, message);
        }
    }

    private String normalize(String planType) {
        String value = planType == null ? null : planType.trim();
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(400, "招生类型不能为空");
        }
        if (value.length() > 50) {
            throw new BusinessException(400, "招生类型不能超过50个字符");
        }
        return value;
    }

    private PlanTypeDictListVO toVO(PlanTypeDict entity) {
        PlanTypeDictListVO vo = new PlanTypeDictListVO();
        vo.setId(entity.getId());
        vo.setPlanType(entity.getPlanType());
        vo.setSortOrder(entity.getSortOrder());
        vo.setIsActive(entity.getIsActive());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
