package com.haifeng.admin.service.impl.algorithm.config;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchAddDTO;
import com.haifeng.admin.dto.algorithm.config.GaokaoBatchQueryDTO;
import com.haifeng.admin.excel.algorithm.config.GaokaoBatchImportDTO;
import com.haifeng.admin.service.algorithm.config.GaokaoBatchService;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchDetailVO;
import com.haifeng.admin.vo.algorithm.config.GaokaoBatchListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.haifeng.common.entity.algorithm.GaokaoBatch;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.GaokaoBatchMapper;
import com.haifeng.common.mapper.algorithm.ScoreLineMapper;
import com.haifeng.common.util.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class GaokaoBatchServiceImpl implements GaokaoBatchService {

    private static final int MAX_ERROR_DISPLAY = 50;
    private static final Set<String> VALID_VOLUNTEER_MODES = Set.of("PARALLEL", "SEQUENTIAL", "SINGLE");
    private static final Set<String> VALID_PROVINCES = Set.of(
            "北京", "天津", "河北", "山西", "内蒙古", "辽宁", "吉林", "黑龙江",
            "上海", "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南",
            "湖北", "湖南", "广东", "广西", "海南", "重庆", "四川", "贵州",
            "云南", "西藏", "陕西", "甘肃", "青海", "宁夏", "新疆"
    );

    private final GaokaoBatchMapper gaokaoBatchMapper;
    private final ScoreLineMapper scoreLineMapper;

    @Override
    public IPage<GaokaoBatchListVO> page(GaokaoBatchQueryDTO dto) {
        Page<GaokaoBatch> page = new Page<>(dto.getPage(), dto.getSize());

        Map<String, Object> params = new HashMap<>();
        params.put("isDeleted", dto.getIsDeleted());
        if (StringUtils.hasText(dto.getProvince())) {
            params.put("province", dto.getProvince().trim());
        }
        if (dto.getYear() != null) {
            params.put("year", dto.getYear());
        }
        if (StringUtils.hasText(dto.getBatchCode())) {
            params.put("batchCode", dto.getBatchCode().trim());
        }
        if (StringUtils.hasText(dto.getStage())) {
            params.put("stage", dto.getStage().trim());
        }
        if (StringUtils.hasText(dto.getBatchName())) {
            params.put("batchName", dto.getBatchName().trim());
        }
        if (StringUtils.hasText(dto.getVolunteerMode())) {
            params.put("volunteerMode", dto.getVolunteerMode().trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(dto.getEligibilityLineType())) {
            params.put("eligibilityLineType", dto.getEligibilityLineType().trim());
        }

        IPage<GaokaoBatch> resultPage = gaokaoBatchMapper.selectPageCustom(page, params);
        return resultPage.convert(this::convertToListVO);
    }

    @Override
    public GaokaoBatchDetailVO detail(Long id) {
        GaokaoBatch entity = gaokaoBatchMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "批次记录不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(GaokaoBatchAddDTO dto) {
        String province = trimToNull(dto.getProvince());
        String batchCode = trimToNull(dto.getBatchCode());
        String stage = trimToNull(dto.getStage());
        String batchName = trimToNull(dto.getBatchName());
        String volunteerMode = trimToUpper(dto.getVolunteerMode());
        String lineType = trimToNull(dto.getEligibilityLineType());
        validateProvince(province);
        validateReferencedLineType(province, dto.getYear(), lineType);

        String stageKey = stageKey(stage);
        Long existingId = gaokaoBatchMapper.selectIdByBusinessKey(province, dto.getYear(), batchCode, stageKey);
        if (existingId != null) {
            throw new BusinessException(400, "该批次记录已存在（相同省份、年份、批次编码、分段）");
        }

        Long deletedId = gaokaoBatchMapper.selectDeletedIdByBusinessKey(province, dto.getYear(), batchCode, stageKey);
        if (deletedId != null) {
            GaokaoBatch deleted = gaokaoBatchMapper.selectByIdIgnoreDeleted(deletedId);
            if (deleted != null) {
                deleted.setProvince(province);
                deleted.setYear(dto.getYear());
                deleted.setBatchCode(batchCode);
                deleted.setStage(stage);
                deleted.setBatchName(batchName);
                deleted.setVolunteerMode(volunteerMode);
                deleted.setGroupCount(dto.getGroupCount());
                deleted.setEligibilityLineType(lineType);
                deleted.setSortNo(dto.getSortNo());
                deleted.setIsDeleted(false);
                gaokaoBatchMapper.updateByIdCustom(deleted);
                log.info("恢复已删除的批次记录，id={}", deletedId);
                return deletedId;
            }
        }

        GaokaoBatch entity = GaokaoBatch.builder()
                .id(SnowflakeIdGenerator.nextId())
                .province(province)
                .year(dto.getYear())
                .batchCode(batchCode)
                .stage(stage)
                .batchName(batchName)
                .volunteerMode(volunteerMode)
                .groupCount(dto.getGroupCount())
                .eligibilityLineType(lineType)
                .sortNo(dto.getSortNo())
                .isDeleted(false)
                .build();

        gaokaoBatchMapper.insert(entity);
        log.info("新增批次记录，province={}, year={}, batchCode={}, stage={}",
                province, dto.getYear(), batchCode, stage);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, GaokaoBatchAddDTO dto) {
        GaokaoBatch existing = gaokaoBatchMapper.selectByIdCustom(id);
        if (existing == null || existing.getIsDeleted()) {
            throw new BusinessException(404, "批次记录不存在");
        }

        String province = trimToNull(dto.getProvince());
        String batchCode = trimToNull(dto.getBatchCode());
        String stage = trimToNull(dto.getStage());
        String batchName = trimToNull(dto.getBatchName());
        String volunteerMode = trimToUpper(dto.getVolunteerMode());
        String lineType = trimToNull(dto.getEligibilityLineType());
        validateProvince(province);
        validateReferencedLineType(province, dto.getYear(), lineType);

        Long existingId = gaokaoBatchMapper.selectIdByBusinessKey(
                province, dto.getYear(), batchCode, stageKey(stage));
        if (existingId != null && !existingId.equals(id)) {
            throw new BusinessException(400, "该批次记录已存在（相同省份、年份、批次编码、分段）");
        }

        existing.setProvince(province);
        existing.setYear(dto.getYear());
        existing.setBatchCode(batchCode);
        existing.setStage(stage);
        existing.setBatchName(batchName);
        existing.setVolunteerMode(volunteerMode);
        existing.setGroupCount(dto.getGroupCount());
        existing.setEligibilityLineType(lineType);
        existing.setSortNo(dto.getSortNo());

        int rows = gaokaoBatchMapper.updateById(existing);
        if (rows == 0) {
            throw new BusinessException(400, "数据已被其他人修改，请刷新后重试");
        }
        log.info("修改批次记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Boolean isDeleted) {
        GaokaoBatch entity = gaokaoBatchMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "批次记录不存在");
        }
        if (isDeleted == null) {
            throw new BusinessException(400, "状态不能为空");
        }
        if (Boolean.FALSE.equals(isDeleted) && Boolean.TRUE.equals(entity.getIsDeleted())) {
            Long activeId = gaokaoBatchMapper.selectIdByBusinessKey(
                    entity.getProvince(), entity.getYear(), entity.getBatchCode(), stageKey(entity.getStage()));
            if (activeId != null && !activeId.equals(id)) {
                throw new BusinessException(400, "相同省份、年份、批次编码、分段的批次已存在，无法恢复");
            }
        }
        gaokaoBatchMapper.updateIsDeletedById(id, isDeleted);
        log.info("更新批次状态成功，id={}，isDeleted={}", id, isDeleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        GaokaoBatch entity = gaokaoBatchMapper.selectByIdCustom(id);
        if (entity == null || entity.getIsDeleted()) {
            throw new BusinessException(404, "批次记录不存在");
        }
        gaokaoBatchMapper.deleteById(id);
        log.info("删除批次记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void hardDelete(Long id) {
        GaokaoBatch entity = gaokaoBatchMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "批次记录不存在");
        }
        gaokaoBatchMapper.hardDeleteById(id);
        log.info("硬删除批次记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        int deleted = gaokaoBatchMapper.batchSoftDelete(ids);
        log.info("批量删除批次记录，请求删除={}条，实际删除={}条", ids.size(), deleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchHardDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        int deleted = gaokaoBatchMapper.batchHardDelete(ids);
        log.info("批量硬删除批次记录，请求删除={}条，实际删除={}条", ids.size(), deleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ImportResultVO importData(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请上传Excel文件");
        }

        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase().endsWith(".xlsx") && !filename.toLowerCase().endsWith(".xls"))) {
            throw new BusinessException(400, "请上传Excel文件（.xlsx或.xls）");
        }

        List<GaokaoBatchImportDTO> dataList;
        try {
            dataList = EasyExcel.read(file.getInputStream())
                    .head(GaokaoBatchImportDTO.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            log.error("读取Excel文件失败", e);
            throw new BusinessException(400, "Excel文件读取失败，请检查文件格式与单元格数据类型");
        }

        if (dataList == null || dataList.isEmpty()) {
            throw new BusinessException(400, "Excel文件中没有数据");
        }

        for (GaokaoBatchImportDTO dto : dataList) {
            dto.setProvince(trimToNull(dto.getProvince()));
            dto.setBatchCode(trimToNull(dto.getBatchCode()));
            dto.setStage(trimToNull(dto.getStage()));
            dto.setBatchName(trimToNull(dto.getBatchName()));
            dto.setVolunteerMode(trimToUpper(dto.getVolunteerMode()));
            dto.setEligibilityLineType(trimToNull(dto.getEligibilityLineType()));
        }

        if (dataList.size() > 1000) {
            throw new BusinessException(400, "单次导入不能超过1000条记录");
        }

        List<String> errors = new ArrayList<>();
        Set<String> excelKeys = new HashSet<>();

        for (int i = 0; i < dataList.size(); i++) {
            int rowNum = i + 2;
            GaokaoBatchImportDTO dto = dataList.get(i);

            if (!StringUtils.hasText(dto.getProvince())) {
                errors.add("第" + rowNum + "行: 省份不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getProvince().length() > 20) {
                errors.add("第" + rowNum + "行: 省份长度不能超过20");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getYear() == null) {
                errors.add("第" + rowNum + "行: 年份不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getYear() < 2000 || dto.getYear() > 2100) {
                errors.add("第" + rowNum + "行: 年份[" + dto.getYear() + "]不合法，只允许2000-2100");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!VALID_PROVINCES.contains(dto.getProvince())) {
                errors.add("第" + rowNum + "行: 省份[" + dto.getProvince() + "]不合法");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!StringUtils.hasText(dto.getBatchCode())) {
                errors.add("第" + rowNum + "行: 批次编码不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getBatchCode().length() > 30) {
                errors.add("第" + rowNum + "行: 批次编码长度不能超过30");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getStage() != null && dto.getStage().length() > 10) {
                errors.add("第" + rowNum + "行: 批次分段长度不能超过10");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!StringUtils.hasText(dto.getBatchName())) {
                errors.add("第" + rowNum + "行: 批次名称不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getBatchName().length() > 50) {
                errors.add("第" + rowNum + "行: 批次名称长度不能超过50");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!StringUtils.hasText(dto.getVolunteerMode())) {
                errors.add("第" + rowNum + "行: 志愿模式不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!VALID_VOLUNTEER_MODES.contains(dto.getVolunteerMode())) {
                errors.add("第" + rowNum + "行: 志愿模式[" + dto.getVolunteerMode() + "]不合法，只允许：PARALLEL/SEQUENTIAL/SINGLE");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getGroupCount() != null && (dto.getGroupCount() < 1 || dto.getGroupCount() > 9999)) {
                errors.add("第" + rowNum + "行: 专业组数[" + dto.getGroupCount() + "]不合法，只允许1-9999");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!StringUtils.hasText(dto.getEligibilityLineType())) {
                errors.add("第" + rowNum + "行: 资格线类型不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getEligibilityLineType().length() > 30) {
                errors.add("第" + rowNum + "行: 资格线类型长度不能超过30");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getSortNo() != null && (dto.getSortNo() < 0 || dto.getSortNo() > 9999)) {
                errors.add("第" + rowNum + "行: 排序[" + dto.getSortNo() + "]不合法，只允许0-9999");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }

            String businessKey = businessKey(dto.getProvince(), dto.getYear(), dto.getBatchCode(), dto.getStage());
            if (excelKeys.contains(businessKey)) {
                errors.add("第" + rowNum + "行: Excel内存在重复记录（相同省份、年份、批次编码、分段）");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            excelKeys.add(businessKey);
        }

        if (!errors.isEmpty()) {
            throw new BusinessException(400, joinErrors(errors));
        }

        List<String> rowErrors = new ArrayList<>();
        int insertCount = 0;
        int updatedCount = 0;
        for (int i = 0; i < dataList.size(); i++) {
            int rowNum = i + 2;
            GaokaoBatchImportDTO dto = dataList.get(i);
            try {
                validateReferencedLineType(dto.getProvince(), dto.getYear(), dto.getEligibilityLineType());

                String stageKey = stageKey(dto.getStage());
                Long deletedId = gaokaoBatchMapper.selectDeletedIdByBusinessKey(
                        dto.getProvince(), dto.getYear(), dto.getBatchCode(), stageKey);
                if (deletedId != null) {
                    GaokaoBatch deleted = gaokaoBatchMapper.selectByIdIgnoreDeleted(deletedId);
                    if (deleted != null) {
                        deleted.setIsDeleted(false);
                        fillBatchGaps(deleted, dto);
                        gaokaoBatchMapper.updateByIdCustom(deleted);
                        updatedCount++;
                        continue;
                    }
                }

                Long existingId = gaokaoBatchMapper.selectIdByBusinessKey(
                        dto.getProvince(), dto.getYear(), dto.getBatchCode(), stageKey);
                if (existingId != null) {
                    GaokaoBatch existing = gaokaoBatchMapper.selectByIdCustom(existingId);
                    if (existing != null) {
                        boolean changed = fillBatchGaps(existing, dto);
                        if (changed) {
                            gaokaoBatchMapper.updateById(existing);
                        }
                        updatedCount++;
                        continue;
                    }
                }

                GaokaoBatch entity = GaokaoBatch.builder()
                        .id(SnowflakeIdGenerator.nextId())
                        .province(dto.getProvince())
                        .year(dto.getYear())
                        .batchCode(dto.getBatchCode())
                        .stage(dto.getStage())
                        .batchName(dto.getBatchName())
                        .volunteerMode(dto.getVolunteerMode())
                        .groupCount(toShort(dto.getGroupCount()))
                        .eligibilityLineType(dto.getEligibilityLineType())
                        .sortNo(toShort(dto.getSortNo()))
                        .isDeleted(false)
                        .build();
                gaokaoBatchMapper.insert(entity);
                insertCount++;
            } catch (Exception e) {
                rowErrors.add("第" + rowNum + "行: 保存失败[" + dto.getProvince() + "/" + dto.getYear()
                        + "/" + dto.getBatchCode() + "/" + stageKey(dto.getStage()) + "]: " + e.getMessage());
                if (rowErrors.size() >= MAX_ERROR_DISPLAY) {
                    break;
                }
            }
        }

        if (!rowErrors.isEmpty()) {
            throw new BusinessException(400, joinErrors(rowErrors));
        }

        log.info("导入批次数据完成: 新增={}条, 补空/恢复={}条", insertCount, updatedCount);
        int total = dataList.size();
        return ImportResultVO.builder()
                .total(total)
                .success(total)
                .failed(0)
                .updated(updatedCount)
                .errors(rowErrors)
                .build();
    }

    private void validateProvince(String province) {
        if (province == null || !VALID_PROVINCES.contains(province)) {
            throw new BusinessException(400, "省份[" + province + "]不合法");
        }
    }

    private void validateReferencedLineType(String province, Short year, String lineType) {
        if (scoreLineMapper.countActiveByLineType(province, year, lineType) == 0) {
            throw new BusinessException(400,
                    "该省份年份下不存在分数线类型[" + lineType + "]，请先在分数线管理中维护");
        }
    }

    private boolean fillBatchGaps(GaokaoBatch e, GaokaoBatchImportDTO dto) {
        boolean changed = false;
        if (!StringUtils.hasText(e.getBatchName()) && StringUtils.hasText(dto.getBatchName())) {
            e.setBatchName(dto.getBatchName());
            changed = true;
        }
        if (!StringUtils.hasText(e.getVolunteerMode()) && StringUtils.hasText(dto.getVolunteerMode())) {
            e.setVolunteerMode(dto.getVolunteerMode());
            changed = true;
        }
        if (e.getGroupCount() == null && dto.getGroupCount() != null) {
            e.setGroupCount(dto.getGroupCount().shortValue());
            changed = true;
        }
        if (!StringUtils.hasText(e.getEligibilityLineType()) && StringUtils.hasText(dto.getEligibilityLineType())) {
            e.setEligibilityLineType(dto.getEligibilityLineType());
            changed = true;
        }
        if (e.getSortNo() == null && dto.getSortNo() != null) {
            e.setSortNo(dto.getSortNo().shortValue());
            changed = true;
        }
        return changed;
    }

    private GaokaoBatchListVO convertToListVO(GaokaoBatch entity) {
        GaokaoBatchListVO vo = new GaokaoBatchListVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setYear(entity.getYear());
        vo.setBatchCode(entity.getBatchCode());
        vo.setStage(entity.getStage());
        vo.setBatchName(entity.getBatchName());
        vo.setVolunteerMode(entity.getVolunteerMode());
        vo.setGroupCount(entity.getGroupCount());
        vo.setEligibilityLineType(entity.getEligibilityLineType());
        vo.setSortNo(entity.getSortNo());
        vo.setIsDeleted(entity.getIsDeleted());
        return vo;
    }

    private GaokaoBatchDetailVO convertToDetailVO(GaokaoBatch entity) {
        GaokaoBatchDetailVO vo = new GaokaoBatchDetailVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setYear(entity.getYear());
        vo.setBatchCode(entity.getBatchCode());
        vo.setStage(entity.getStage());
        vo.setBatchName(entity.getBatchName());
        vo.setVolunteerMode(entity.getVolunteerMode());
        vo.setGroupCount(entity.getGroupCount());
        vo.setEligibilityLineType(entity.getEligibilityLineType());
        vo.setSortNo(entity.getSortNo());
        vo.setIsDeleted(entity.getIsDeleted());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String trimToUpper(String value) {
        return StringUtils.hasText(value) ? value.trim().toUpperCase(Locale.ROOT) : null;
    }

    private static String stageKey(String stage) {
        return StringUtils.hasText(stage) ? stage.trim() : "";
    }

    private static Short toShort(Integer value) {
        return value == null ? null : value.shortValue();
    }

    private static String businessKey(String province, Short year, String batchCode, String stage) {
        return province + "_" + year + "_" + batchCode + "_" + stageKey(stage);
    }

    private String joinErrors(List<String> errList) {
        int shown = Math.min(errList.size(), MAX_ERROR_DISPLAY);
        String joined = String.join("; ", errList.subList(0, shown));
        if (errList.size() > MAX_ERROR_DISPLAY) {
            joined += "; ...仅显示前" + MAX_ERROR_DISPLAY + "条，共" + errList.size() + "条错误";
        }
        return joined;
    }
}
