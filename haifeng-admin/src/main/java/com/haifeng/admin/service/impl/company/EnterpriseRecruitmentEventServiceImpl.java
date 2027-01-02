package com.haifeng.admin.service.impl.company;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.exception.ExcelAnalysisException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventAddDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventQueryDTO;
import com.haifeng.admin.dto.company.EnterpriseRecruitmentEventUpdateDTO;
import com.haifeng.admin.excel.company.EnterpriseRecruitmentEventExcelDTO;
import com.haifeng.admin.service.company.EnterpriseRecruitmentEventService;
import com.haifeng.admin.vo.company.EnterpriseRecruitmentEventVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.haifeng.common.entity.company.Enterprise;
import com.haifeng.common.entity.company.EnterpriseRecruitmentEvent;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.company.EnterpriseMapper;
import com.haifeng.common.mapper.company.EnterpriseRecruitmentEventMapper;
import com.haifeng.common.util.SnowflakeIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 企业招聘活动 Service
 * 数据库与业务层均不做字段取值/枚举限制；状态按时间实时计算，isClosed 仅表示人工关停。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnterpriseRecruitmentEventServiceImpl implements EnterpriseRecruitmentEventService {

    private final EnterpriseRecruitmentEventMapper eventMapper;
    private final EnterpriseMapper enterpriseMapper;

    private static final int MAX_IMPORT_ROWS = 3000;
    private static final int MAX_ERROR_DISPLAY = 50;
    private static final String SHEET_NAME = "招聘活动";

    private static final Set<String> TRUE_VALUES = Set.of("是", "true", "1", "关停", "已关停", "关闭", "y", "yes");
    private static final Set<String> FALSE_VALUES = Set.of("否", "false", "0", "开启", "正常", "n", "no");

    @Override
    public IPage<EnterpriseRecruitmentEventVO> page(EnterpriseRecruitmentEventQueryDTO dto) {
        Page<EnterpriseRecruitmentEvent> page = new Page<>(dto.getPage(), dto.getSize());
        LambdaQueryWrapper<EnterpriseRecruitmentEvent> wrapper = new LambdaQueryWrapper<>();
        if (dto.getEnterpriseId() != null) {
            wrapper.eq(EnterpriseRecruitmentEvent::getEnterpriseId, dto.getEnterpriseId());
        }
        if (StringUtils.hasText(dto.getTitle())) {
            wrapper.like(EnterpriseRecruitmentEvent::getTitle, dto.getTitle());
        }
        if (StringUtils.hasText(dto.getType())) {
            wrapper.eq(EnterpriseRecruitmentEvent::getType, dto.getType());
        }
        if (StringUtils.hasText(dto.getSchool())) {
            wrapper.like(EnterpriseRecruitmentEvent::getSchool, dto.getSchool());
        }
        if (dto.getIsClosed() != null) {
            wrapper.eq(EnterpriseRecruitmentEvent::getIsClosed, dto.getIsClosed());
        }
        wrapper.eq(EnterpriseRecruitmentEvent::getIsDeleted, false);
        wrapper.orderByDesc(EnterpriseRecruitmentEvent::getCreatedAt);

        IPage<EnterpriseRecruitmentEvent> result = eventMapper.selectPage(page, wrapper);
        Map<Long, String> enterpriseNames = loadEnterpriseNames(
                result.getRecords() == null ? List.of()
                        : result.getRecords().stream().map(EnterpriseRecruitmentEvent::getEnterpriseId).toList());
        return result.convert(e -> toVO(e, enterpriseNames.get(e.getEnterpriseId())));
    }

    @Override
    public EnterpriseRecruitmentEventVO detail(Long id) {
        EnterpriseRecruitmentEvent event = eventMapper.selectById(id);
        if (event == null) {
            throw new BusinessException(404, "招聘活动不存在");
        }
        Enterprise enterprise = enterpriseMapper.selectByIdCustom(event.getEnterpriseId());
        return toVO(event, enterprise == null ? null : enterprise.getEnterpriseName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(EnterpriseRecruitmentEventAddDTO dto) {
        Enterprise enterprise = enterpriseMapper.selectByIdCustom(dto.getEnterpriseId());
        if (enterprise == null) {
            throw new BusinessException(404, "企业不存在");
        }
        OffsetDateTime now = OffsetDateTime.now();
        Long id = SnowflakeIdGenerator.nextId();
        EnterpriseRecruitmentEvent event = EnterpriseRecruitmentEvent.builder()
                .id(id)
                .enterpriseId(dto.getEnterpriseId())
                .title(dto.getTitle())
                .type(dto.getType())
                .tags(cleanList(dto.getTags()))
                .startTime(dto.getStartTime())
                .endTime(dto.getEndTime())
                .school(dto.getSchool())
                .venue(dto.getVenue())
                .targetMajors(cleanList(dto.getTargetMajors()))
                .positionNames(cleanList(dto.getPositionNames()))
                .isClosed(dto.getIsClosed() != null ? dto.getIsClosed() : false)
                .isDeleted(false)
                .createdAt(now)
                .updatedAt(now)
                .build();
        eventMapper.insert(event);
        log.info("新增招聘活动成功: id={}, enterpriseId={}, title={}", id, dto.getEnterpriseId(), dto.getTitle());
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, EnterpriseRecruitmentEventUpdateDTO dto) {
        EnterpriseRecruitmentEvent event = eventMapper.selectById(id);
        if (event == null) {
            throw new BusinessException(404, "招聘活动不存在");
        }
        event.setTitle(dto.getTitle());
        event.setType(dto.getType());
        event.setTags(cleanList(dto.getTags()));
        event.setStartTime(dto.getStartTime());
        event.setEndTime(dto.getEndTime());
        event.setSchool(dto.getSchool());
        event.setVenue(dto.getVenue());
        event.setTargetMajors(cleanList(dto.getTargetMajors()));
        event.setPositionNames(cleanList(dto.getPositionNames()));
        event.setIsClosed(dto.getIsClosed() != null ? dto.getIsClosed() : false);
        event.setUpdatedAt(OffsetDateTime.now());
        eventMapper.updateById(event);
        log.info("更新招聘活动成功: id={}, title={}", id, dto.getTitle());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (eventMapper.selectById(id) == null) {
            throw new BusinessException(404, "招聘活动不存在");
        }
        eventMapper.deleteById(id);
        log.info("删除招聘活动成功: id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的招聘活动");
        }
        eventMapper.deleteByIds(ids);
        log.info("批量删除招聘活动成功: 数量={}", ids.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ImportResultVO importEvents(MultipartFile file) {
        List<String> errorMsgs = new ArrayList<>();
        List<EnterpriseRecruitmentEvent> toInsert = new ArrayList<>();
        List<EnterpriseRecruitmentEvent> toUpdate = new ArrayList<>();
        // 企业名称 -> 企业ID（缓存，避免同文件重复查库）
        Map<String, Long> enterpriseNameToIdMap = new HashMap<>();
        // 文件内 (enterpriseId, 活动名称) 重复检查
        Set<String> eventKeysInFile = new HashSet<>();
        int insertCount = 0;
        int updatedCount = 0;

        try {
            // EasyExcel 对不存在的 sheet 静默返回空列表，导入前用 POI 枚举校验
            try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
                if (workbook.getSheet(SHEET_NAME) == null) {
                    throw new BusinessException(400, "导入失败：未找到名为「" + SHEET_NAME + "」的工作表");
                }
            }

            List<EnterpriseRecruitmentEventExcelDTO> rows;
            try (InputStream in = file.getInputStream()) {
                rows = EasyExcel.read(in)
                        .head(EnterpriseRecruitmentEventExcelDTO.class)
                        .sheet(SHEET_NAME)
                        .doReadSync();
            }
            if (rows == null || rows.isEmpty()) {
                throw new BusinessException(400, "导入失败：「" + SHEET_NAME + "」工作表为空");
            }
            if (rows.size() > MAX_IMPORT_ROWS) {
                throw new BusinessException(400, "导入失败：单次导入数量不能超过" + MAX_IMPORT_ROWS + "行");
            }

            OffsetDateTime now = OffsetDateTime.now();
            for (int i = 0; i < rows.size(); i++) {
                int rowNum = i + 2;
                EnterpriseRecruitmentEventExcelDTO data = rows.get(i);
                String enterpriseName = null;
                String title = null;
                try {
                    enterpriseName = trimToNull(data.getEnterpriseName());
                    title = trimToNull(data.getTitle());
                    if (enterpriseName == null) {
                        errorMsgs.add("招聘活动第" + rowNum + "行：企业名称不能为空");
                        continue;
                    }
                    if (title == null) {
                        errorMsgs.add("招聘活动第" + rowNum + "行：活动名称不能为空");
                        continue;
                    }

                    // 按企业名称解析 enterprise_id（企业名称在 t_enterprise 中唯一）
                    Long enterpriseId = enterpriseNameToIdMap.get(enterpriseName);
                    if (enterpriseId == null) {
                        enterpriseId = enterpriseMapper.findIdByEnterpriseName(enterpriseName);
                        if (enterpriseId == null) {
                            errorMsgs.add("招聘活动第" + rowNum + "行：企业名称'" + enterpriseName + "'在数据库中不存在");
                            continue;
                        }
                        enterpriseNameToIdMap.put(enterpriseName, enterpriseId);
                    }

                    String eventKey = enterpriseId + "_" + title;
                    if (eventKeysInFile.contains(eventKey)) {
                        errorMsgs.add("招聘活动第" + rowNum + "行：企业'" + enterpriseName
                                + "'的活动'" + title + "'在文件中重复");
                        continue;
                    }
                    eventKeysInFile.add(eventKey);

                    Boolean isClosed = parseClosed(data.getIsClosedText());
                    EnterpriseRecruitmentEvent existing = eventMapper.selectByEnterpriseIdAndTitle(enterpriseId, title);
                    if (existing != null) {
                        boolean changed = mergeIfBlank(existing, data, isClosed, now);
                        if (changed) {
                            toUpdate.add(existing);
                        }
                        updatedCount++;
                        continue;
                    }

                    toInsert.add(EnterpriseRecruitmentEvent.builder()
                            .id(SnowflakeIdGenerator.nextId())
                            .enterpriseId(enterpriseId)
                            .title(title)
                            .type(trimToNull(data.getType()))
                            .tags(cleanList(data.getTags()))
                            .startTime(data.getStartTime())
                            .endTime(data.getEndTime())
                            .school(trimToNull(data.getSchool()))
                            .venue(trimToNull(data.getVenue()))
                            .targetMajors(cleanList(data.getTargetMajors()))
                            .positionNames(cleanList(data.getPositionNames()))
                            .isClosed(isClosed != null ? isClosed : false)
                            .isDeleted(false)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                    insertCount++;
                } catch (Exception e) {
                    errorMsgs.add("招聘活动第" + rowNum + "行：处理失败[" + enterpriseName + "]："
                            + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                }
            }

            // 校验全过才落库，有错整批回滚
            if (!errorMsgs.isEmpty()) {
                throw buildImportException(errorMsgs);
            }

            if (!toInsert.isEmpty()) {
                eventMapper.insertBatch(toInsert);
            }
            for (EnterpriseRecruitmentEvent e : toUpdate) {
                eventMapper.updateById(e);
            }

            log.info("导入招聘活动成功：共{}行，新增{}，补齐/已存在{}", rows.size(), insertCount, updatedCount);
            return ImportResultVO.builder()
                    .total(rows.size())
                    .success(insertCount + updatedCount)
                    .failed(0)
                    .updated(updatedCount)
                    .errors(null)
                    .build();

        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            log.error("读取招聘活动Excel文件失败", e);
            throw new BusinessException(500, "读取Excel文件失败：" + (e.getMessage() != null ? e.getMessage() : ""));
        } catch (ExcelAnalysisException e) {
            log.error("解析招聘活动Excel数据失败（数据格式/类型问题）", e);
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            throw new BusinessException(400, "解析Excel数据失败，请检查格式与数据类型：" + detail);
        } catch (Exception e) {
            log.error("导入招聘活动失败", e);
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            throw new BusinessException(400, "解析Excel数据失败：" + e.getClass().getSimpleName() + " - " + detail);
        }
    }

    /**
     * 补空不覆盖：仅当库中字段为 NULL/空集合且导入有值时填充。
     */
    private boolean mergeIfBlank(EnterpriseRecruitmentEvent existing,
                                 EnterpriseRecruitmentEventExcelDTO dto,
                                 Boolean isClosed, OffsetDateTime now) {
        boolean changed = false;
        if (existing.getType() == null && StringUtils.hasText(dto.getType())) {
            existing.setType(dto.getType().trim());
            changed = true;
        }
        if ((existing.getTags() == null || existing.getTags().isEmpty())
                && cleanList(dto.getTags()) != null) {
            existing.setTags(cleanList(dto.getTags()));
            changed = true;
        }
        if (existing.getStartTime() == null && dto.getStartTime() != null) {
            existing.setStartTime(dto.getStartTime());
            changed = true;
        }
        if (existing.getEndTime() == null && dto.getEndTime() != null) {
            existing.setEndTime(dto.getEndTime());
            changed = true;
        }
        if (existing.getSchool() == null && StringUtils.hasText(dto.getSchool())) {
            existing.setSchool(dto.getSchool().trim());
            changed = true;
        }
        if (existing.getVenue() == null && StringUtils.hasText(dto.getVenue())) {
            existing.setVenue(dto.getVenue().trim());
            changed = true;
        }
        if ((existing.getTargetMajors() == null || existing.getTargetMajors().isEmpty())
                && cleanList(dto.getTargetMajors()) != null) {
            existing.setTargetMajors(cleanList(dto.getTargetMajors()));
            changed = true;
        }
        if ((existing.getPositionNames() == null || existing.getPositionNames().isEmpty())
                && cleanList(dto.getPositionNames()) != null) {
            existing.setPositionNames(cleanList(dto.getPositionNames()));
            changed = true;
        }
        if (existing.getIsClosed() == null && isClosed != null) {
            existing.setIsClosed(isClosed);
            changed = true;
        }
        if (changed) {
            existing.setUpdatedAt(now);
        }
        return changed;
    }

    private BusinessException buildImportException(List<String> errorMsgs) {
        int display = Math.min(errorMsgs.size(), MAX_ERROR_DISPLAY);
        String joined = String.join("；", errorMsgs.subList(0, display));
        String tail = errorMsgs.size() > MAX_ERROR_DISPLAY
                ? "（仅展示前" + MAX_ERROR_DISPLAY + "条，完整错误请查看后端日志）"
                : "";
        return new BusinessException(400, "导入失败，共" + errorMsgs.size() + "行存在错误，已全部回滚。错误信息：" + joined + tail);
    }

    private Map<Long, String> loadEnterpriseNames(List<Long> enterpriseIds) {
        if (enterpriseIds == null || enterpriseIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinct = enterpriseIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        List<Enterprise> enterprises = enterpriseMapper.selectList(
                new LambdaQueryWrapper<Enterprise>().in(Enterprise::getId, distinct));
        for (Enterprise e : enterprises) {
            names.put(e.getId(), e.getEnterpriseName());
        }
        return names;
    }

    private EnterpriseRecruitmentEventVO toVO(EnterpriseRecruitmentEvent e, String enterpriseName) {
        EnterpriseRecruitmentEventVO vo = new EnterpriseRecruitmentEventVO();
        vo.setId(e.getId());
        vo.setEnterpriseId(e.getEnterpriseId());
        vo.setEnterpriseName(enterpriseName);
        vo.setTitle(e.getTitle());
        vo.setType(e.getType());
        vo.setTags(e.getTags());
        vo.setSchool(e.getSchool());
        vo.setVenue(e.getVenue());
        vo.setTargetMajors(e.getTargetMajors());
        vo.setPositionNames(e.getPositionNames());
        vo.setIsClosed(e.getIsClosed());
        vo.setIsDeleted(e.getIsDeleted());
        if (e.getStartTime() != null) {
            vo.setStartTime(e.getStartTime().toLocalDateTime());
        }
        if (e.getEndTime() != null) {
            vo.setEndTime(e.getEndTime().toLocalDateTime());
        }
        if (e.getCreatedAt() != null) {
            vo.setCreatedAt(e.getCreatedAt().toLocalDateTime());
        }
        if (e.getUpdatedAt() != null) {
            vo.setUpdatedAt(e.getUpdatedAt().toLocalDateTime());
        }
        return vo;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private List<String> cleanList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<String> cleaned = values.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private Boolean parseClosed(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if (TRUE_VALUES.contains(v)) {
            return true;
        }
        if (FALSE_VALUES.contains(v)) {
            return false;
        }
        return null;
    }
}
