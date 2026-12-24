package com.haifeng.admin.service.impl.algorithm.constraint;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.constraint.ConstraintDictAddDTO;
import com.haifeng.admin.dto.algorithm.constraint.ConstraintDictQueryDTO;
import org.springframework.util.StringUtils;
import com.haifeng.admin.service.algorithm.constraint.ConstraintDictService;
import com.haifeng.admin.vo.algorithm.constraint.ConstraintDictDetailVO;
import com.haifeng.admin.vo.algorithm.constraint.ConstraintDictListVO;
import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.constant.RedisKeyConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConstraintDictServiceImpl implements ConstraintDictService {

    private final ConstraintDictMapper constraintDictMapper;
    private final RedisTemplate<String, Object> redisTemplate;

    private static final Set<String> VALID_CHECK_FIELDS = Set.of(
            "gender",
            "subject_type",
            "score_chinese", "score_math", "score_foreign_language",
            "score_physics", "score_chemistry", "score_biology", "score_politics", "score_history", "score_geography",
            "score_technology",
            "vision_type", "is_color_blind", "is_color_weak", "is_single_color_recognizable",
            "vision_left", "vision_right", "has_smell_disorder", "hearing", "infectious_disease",
            "height_cm", "weight_kg", "is_left_handed", "has_tattoo", "has_scar", "has_stutter",
            "fitness_50m", "fitness_long_jump", "fitness_1000m", "fitness_pullup",
            "is_fresh_graduate", "ethnicity", "birth_date", "marital_status", "oral_exam_level",
            "political_status", "household_type", "is_poverty_county",
            "household_county_code", "school_county_code", "local_study_years",
            "guardian_household_same", "special_plan_signup_status",
            "foreign_language",
            "gaokao_year", "gaokao_province", "score", "policy_bonus", "rank", "rank_source", "reform_model",
            "batch", "batch_data_year", "batch_line_score", "score_above_line",
            "political_review_status", "tuition_affordability",
            "intended_major", "target_city", "budget_total", "accept_abroad",
            "second_subject_type", "third_subject_type",
            "other_health_conditions", "accept_grassroot", "accept_shift_work",
            "accept_night_work", "accept_business_trip", "accept_relocation",
            "interest_direction", "rejected_industries", "stay_in_province",
            "family_resources", "career_dev_path", "rejected_directions",
            "personality_traits"
    );

    @Override
    public IPage<ConstraintDictListVO> page(ConstraintDictQueryDTO dto) {
        Page<ConstraintDict> page = new Page<>(dto.getPage(), dto.getSize());
        LambdaQueryWrapper<ConstraintDict> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(dto.getName())) {
            wrapper.like(ConstraintDict::getName, dto.getName());
        }
        wrapper.orderByAsc(ConstraintDict::getSortOrder).orderByAsc(ConstraintDict::getCode);
        IPage<ConstraintDict> resultPage = constraintDictMapper.selectPage(page, wrapper);
        return resultPage.convert(this::convertToListVO);
    }

    @Override
    public ConstraintDictDetailVO detail(String code) {
        ConstraintDict entity = constraintDictMapper.selectById(code);
        if (entity == null) {
            throw new BusinessException(404, "约束字典不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(ConstraintDictAddDTO dto) {
        ConstraintDict deleted = constraintDictMapper.selectDeletedByCode(dto.getCode());
        if (deleted != null) {
            if (constraintDictMapper.countByNameExclude(dto.getName(), dto.getCode()) > 0) {
                throw new BusinessException(400, "约束名称已存在");
            }
            validateCheckField(dto.getCheckField());
            deleted.setName(dto.getName());
            deleted.setCategory(dto.getCategory());
            deleted.setDescription(dto.getDescription());
            deleted.setSeverity(dto.getSeverity());
            deleted.setCheckField(dto.getCheckField());
            deleted.setCheckOperator(dto.getCheckOperator());
            deleted.setCheckValue(dto.getCheckValue());
            deleted.setExtraField(dto.getExtraField());
            deleted.setExtraOperator(dto.getExtraOperator());
            deleted.setExtraValue(dto.getExtraValue());
            deleted.setSortOrder(dto.getSortOrder());
            deleted.setIsActive(dto.getIsActive());
            deleted.setIsDeleted(false);
            deleted.setVersion(0);
            constraintDictMapper.updateById(deleted);
            log.info("恢复已删除约束字典，code={}", dto.getCode());
            evictCache();
            return;
        }
        if (constraintDictMapper.selectById(dto.getCode()) != null) {
            throw new BusinessException(400, "约束代码已存在");
        }
        if (constraintDictMapper.countByName(dto.getName()) > 0) {
            throw new BusinessException(400, "约束名称已存在");
        }
        validateCheckField(dto.getCheckField());

        ConstraintDict entity = ConstraintDict.builder()
                .code(dto.getCode()).name(dto.getName()).category(dto.getCategory())
                .description(dto.getDescription()).severity(dto.getSeverity())
                .checkField(dto.getCheckField()).checkOperator(dto.getCheckOperator())
                .checkValue(dto.getCheckValue()).extraField(dto.getExtraField())
                .extraOperator(dto.getExtraOperator()).extraValue(dto.getExtraValue())
                .sortOrder(dto.getSortOrder()).isActive(dto.getIsActive())
                .isDeleted(false).version(0).build();
        constraintDictMapper.insert(entity);
        log.info("新增约束字典，code={}", dto.getCode());
        evictCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(String code, ConstraintDictAddDTO dto) {
        ConstraintDict existing = constraintDictMapper.selectById(code);
        if (existing == null) {
            throw new BusinessException(404, "约束字典不存在");
        }
        if (constraintDictMapper.countByNameExclude(dto.getName(), code) > 0) {
            throw new BusinessException(400, "约束名称已存在");
        }
        validateCheckField(dto.getCheckField());

        existing.setName(dto.getName());
        existing.setCategory(dto.getCategory());
        existing.setDescription(dto.getDescription());
        existing.setSeverity(dto.getSeverity());
        existing.setCheckField(dto.getCheckField());
        existing.setCheckOperator(dto.getCheckOperator());
        existing.setCheckValue(dto.getCheckValue());
        existing.setExtraField(dto.getExtraField());
        existing.setExtraOperator(dto.getExtraOperator());
        existing.setExtraValue(dto.getExtraValue());
        existing.setSortOrder(dto.getSortOrder());
        existing.setIsActive(dto.getIsActive());
        constraintDictMapper.updateById(existing);
        log.info("修改约束字典，code={}", code);
        evictCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void toggleActive(String code) {
        ConstraintDict existing = constraintDictMapper.selectById(code);
        if (existing == null) {
            throw new BusinessException(404, "约束字典不存在");
        }
        existing.setIsActive(!existing.getIsActive());
        constraintDictMapper.updateById(existing);
        log.info("切换约束字典状态，code={}, isActive={}", code, existing.getIsActive());
        evictCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String code) {
        ConstraintDict existing = constraintDictMapper.selectById(code);
        if (existing == null) {
            throw new BusinessException(404, "约束字典不存在");
        }
        int affected = constraintDictMapper.physicalDeleteById(code);
        if (affected == 0) {
            throw new BusinessException(404, "约束字典不存在");
        }
        log.info("物理删除约束字典，code={}", code);
        evictCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        int count = constraintDictMapper.physicalDeleteBatchIds(codes);
        log.info("批量物理删除约束字典，请求{}条，实际删除{}条", codes.size(), count);
        evictCache();
    }

    private void validateCheckField(String checkField) {
        if (checkField != null && !checkField.isEmpty() && !VALID_CHECK_FIELDS.contains(checkField)) {
            throw new BusinessException(400, "check_field不合法，只允许高考档案表字段");
        }
    }

    private void evictCache() {
        try {
            redisTemplate.delete(RedisKeyConstant.CONSTRAINT_ACTIVE_LIST_KEY);
        } catch (Exception e) {
            log.warn("清除约束缓存失败", e);
        }
    }

    private ConstraintDictListVO convertToListVO(ConstraintDict entity) {
        ConstraintDictListVO vo = new ConstraintDictListVO();
        vo.setCode(entity.getCode());
        vo.setName(entity.getName());
        vo.setCategory(entity.getCategory());
        vo.setSeverity(entity.getSeverity());
        vo.setCheckField(entity.getCheckField());
        vo.setIsActive(entity.getIsActive());
        vo.setIsDeleted(entity.getIsDeleted());
        vo.setVersion(entity.getVersion());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    private ConstraintDictDetailVO convertToDetailVO(ConstraintDict entity) {
        ConstraintDictDetailVO vo = new ConstraintDictDetailVO();
        vo.setCode(entity.getCode());
        vo.setName(entity.getName());
        vo.setCategory(entity.getCategory());
        vo.setDescription(entity.getDescription());
        vo.setSeverity(entity.getSeverity());
        vo.setCheckField(entity.getCheckField());
        vo.setCheckOperator(entity.getCheckOperator());
        vo.setCheckValue(entity.getCheckValue());
        vo.setExtraField(entity.getExtraField());
        vo.setExtraOperator(entity.getExtraOperator());
        vo.setExtraValue(entity.getExtraValue());
        vo.setSortOrder(entity.getSortOrder());
        vo.setIsActive(entity.getIsActive());
        vo.setVersion(entity.getVersion());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
