package com.haifeng.admin.service.impl.algorithm.config;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.config.ScoreLineAddDTO;
import com.haifeng.admin.dto.algorithm.config.ScoreLineQueryDTO;
import com.haifeng.admin.excel.algorithm.config.ScoreLineImportDTO;
import com.haifeng.admin.service.algorithm.config.ScoreLineService;
import com.haifeng.admin.vo.algorithm.config.ScoreLineDetailVO;
import com.haifeng.admin.vo.algorithm.config.ScoreLineListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.haifeng.common.entity.algorithm.ScoreLine;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.GaokaoBatchMapper;
import com.haifeng.common.mapper.algorithm.ScoreLineMapper;
import com.haifeng.common.util.SnowflakeIdGenerator;
import com.haifeng.common.util.SubjectCategoryUtil;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoreLineServiceImpl implements ScoreLineService {

    private static final int MAX_ERROR_DISPLAY = 50;
    private static final Set<String> VALID_PROVINCES = Set.of(
            "北京", "天津", "河北", "山西", "内蒙古", "辽宁", "吉林", "黑龙江",
            "上海", "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南",
            "湖北", "湖南", "广东", "广西", "海南", "重庆", "四川", "贵州",
            "云南", "西藏", "陕西", "甘肃", "青海", "宁夏", "新疆"
    );

    private final ScoreLineMapper scoreLineMapper;
    private final GaokaoBatchMapper gaokaoBatchMapper;

    @Override
    public IPage<ScoreLineListVO> page(ScoreLineQueryDTO dto) {
        Page<ScoreLine> page = new Page<>(dto.getPage(), dto.getSize());

        Map<String, Object> params = new HashMap<>();
        params.put("isDeleted", dto.getIsDeleted());
        if (StringUtils.hasText(dto.getProvince())) {
            params.put("province", dto.getProvince().trim());
        }
        if (dto.getYear() != null) {
            params.put("year", dto.getYear());
        }
        if (StringUtils.hasText(dto.getSubjectType())) {
            params.put("subjectType", dto.getSubjectType().trim());
        }
        if (StringUtils.hasText(dto.getLineType())) {
            params.put("lineType", dto.getLineType().trim());
        }
        if (dto.getScore() != null) {
            params.put("score", dto.getScore());
        }
        if (dto.getRankLine() != null) {
            params.put("rankLine", dto.getRankLine());
        }
        if (StringUtils.hasText(dto.getCaliber())) {
            params.put("caliber", dto.getCaliber().trim());
        }

        IPage<ScoreLine> resultPage = scoreLineMapper.selectPageCustom(page, params);
        return resultPage.convert(this::convertToListVO);
    }

    @Override
    public ScoreLineDetailVO detail(Long id) {
        ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "分数线记录不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(ScoreLineAddDTO dto) {
        String province = trimToNull(dto.getProvince());
        String subjectType = trimToNull(dto.getSubjectType());
        String lineType = trimToNull(dto.getLineType());
        validateProvince(province);
        validateSubjectType(subjectType);

        Long existingId = scoreLineMapper.selectIdByBusinessKey(
                province, dto.getYear(), subjectType, lineType);
        if (existingId != null) {
            throw new BusinessException(400, "该分数线记录已存在（相同省份、年份、科类、分数线类型）");
        }

        Long deletedId = scoreLineMapper.selectDeletedIdByBusinessKey(
                province, dto.getYear(), subjectType, lineType);
        if (deletedId != null) {
            ScoreLine deleted = scoreLineMapper.selectByIdIgnoreDeleted(deletedId);
            if (deleted != null) {
                deleted.setProvince(province);
                deleted.setYear(dto.getYear());
                deleted.setSubjectType(subjectType);
                deleted.setLineType(lineType);
                deleted.setScore(dto.getScore());
                deleted.setRankLine(dto.getRankLine());
                deleted.setCaliber(trimToNull(dto.getCaliber()));
                deleted.setIsDeleted(false);
                scoreLineMapper.updateByIdCustom(deleted);
                log.info("恢复已删除的分数线记录，id={}", deletedId);
                return deletedId;
            }
        }

        ScoreLine entity = ScoreLine.builder()
                .id(SnowflakeIdGenerator.nextId())
                .province(province)
                .year(dto.getYear())
                .subjectType(subjectType)
                .lineType(lineType)
                .score(dto.getScore())
                .rankLine(dto.getRankLine())
                .caliber(trimToNull(dto.getCaliber()))
                .isDeleted(false)
                .build();

        scoreLineMapper.insert(entity);
        log.info("新增分数线记录，province={}, year={}, subjectType={}, lineType={}",
                province, dto.getYear(), subjectType, lineType);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ScoreLineAddDTO dto) {
        ScoreLine existing = scoreLineMapper.selectByIdCustom(id);
        if (existing == null || existing.getIsDeleted()) {
            throw new BusinessException(404, "分数线记录不存在");
        }

        String province = trimToNull(dto.getProvince());
        String subjectType = trimToNull(dto.getSubjectType());
        String lineType = trimToNull(dto.getLineType());
        validateProvince(province);
        validateSubjectType(subjectType);

        boolean keyChanged = !Objects.equals(existing.getProvince(), province)
                || !Objects.equals(existing.getYear(), dto.getYear())
                || !Objects.equals(existing.getSubjectType(), subjectType)
                || !Objects.equals(existing.getLineType(), lineType);
        if (keyChanged) {
            assertNotReferenced(existing.getProvince(), existing.getYear(), existing.getLineType(), "修改");
        }

        Long existingId = scoreLineMapper.selectIdByBusinessKey(
                province, dto.getYear(), subjectType, lineType);
        if (existingId != null && !existingId.equals(id)) {
            throw new BusinessException(400, "该分数线记录已存在（相同省份、年份、科类、分数线类型）");
        }

        existing.setProvince(province);
        existing.setYear(dto.getYear());
        existing.setSubjectType(subjectType);
        existing.setLineType(lineType);
        existing.setScore(dto.getScore());
        existing.setRankLine(dto.getRankLine());
        existing.setCaliber(trimToNull(dto.getCaliber()));

        int rows = scoreLineMapper.updateById(existing);
        if (rows == 0) {
            throw new BusinessException(400, "数据已被其他人修改，请刷新后重试");
        }
        log.info("修改分数线记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Boolean isDeleted) {
        ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "分数线记录不存在");
        }
        if (isDeleted == null) {
            throw new BusinessException(400, "状态不能为空");
        }
        if (isDeleted) {
            assertNotReferenced(entity.getProvince(), entity.getYear(), entity.getLineType(), "禁用");
        } else if (Boolean.TRUE.equals(entity.getIsDeleted())) {
            Long activeId = scoreLineMapper.selectIdByBusinessKey(
                    entity.getProvince(), entity.getYear(), entity.getSubjectType(), entity.getLineType());
            if (activeId != null && !activeId.equals(id)) {
                throw new BusinessException(400, "相同省份、年份、科类、分数线类型的记录已存在，无法恢复");
            }
        }
        scoreLineMapper.updateIsDeletedById(id, isDeleted);
        log.info("更新分数线状态成功，id={}，isDeleted={}", id, isDeleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
        if (entity == null || entity.getIsDeleted()) {
            throw new BusinessException(404, "分数线记录不存在");
        }
        assertNotReferenced(entity.getProvince(), entity.getYear(), entity.getLineType(), "删除");
        scoreLineMapper.deleteById(id);
        log.info("删除分数线记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void hardDelete(Long id) {
        ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
        if (entity == null) {
            throw new BusinessException(404, "分数线记录不存在");
        }
        assertNotReferenced(entity.getProvince(), entity.getYear(), entity.getLineType(), "硬删除");
        scoreLineMapper.hardDeleteById(id);
        log.info("硬删除分数线记录，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        for (Long id : ids) {
            ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
            if (entity != null && !entity.getIsDeleted()) {
                assertNotReferenced(entity.getProvince(), entity.getYear(), entity.getLineType(), "删除");
            }
        }
        int deleted = scoreLineMapper.batchSoftDelete(ids);
        log.info("批量删除分数线记录，请求删除={}条，实际删除={}条", ids.size(), deleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchHardDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的记录");
        }
        for (Long id : ids) {
            ScoreLine entity = scoreLineMapper.selectByIdCustom(id);
            if (entity != null) {
                assertNotReferenced(entity.getProvince(), entity.getYear(), entity.getLineType(), "硬删除");
            }
        }
        int deleted = scoreLineMapper.batchHardDelete(ids);
        log.info("批量硬删除分数线记录，请求删除={}条，实际删除={}条", ids.size(), deleted);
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

        List<ScoreLineImportDTO> dataList;
        try {
            dataList = EasyExcel.read(file.getInputStream())
                    .head(ScoreLineImportDTO.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            log.error("读取Excel文件失败", e);
            throw new BusinessException(400, "Excel文件读取失败，请检查文件格式与单元格数据类型");
        }

        if (dataList == null || dataList.isEmpty()) {
            throw new BusinessException(400, "Excel文件中没有数据");
        }

        for (ScoreLineImportDTO dto : dataList) {
            dto.setProvince(trimToNull(dto.getProvince()));
            dto.setSubjectType(trimToNull(dto.getSubjectType()));
            dto.setLineType(trimToNull(dto.getLineType()));
            dto.setCaliber(trimToNull(dto.getCaliber()));
        }

        if (dataList.size() > 1000) {
            throw new BusinessException(400, "单次导入不能超过1000条记录");
        }

        List<String> errors = new ArrayList<>();
        Set<String> excelKeys = new HashSet<>();

        for (int i = 0; i < dataList.size(); i++) {
            int rowNum = i + 2;
            ScoreLineImportDTO dto = dataList.get(i);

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
            if (!StringUtils.hasText(dto.getSubjectType())) {
                errors.add("第" + rowNum + "行: 科类不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getSubjectType().length() > 20) {
                errors.add("第" + rowNum + "行: 科类长度不能超过20");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!SubjectCategoryUtil.ALL.contains(dto.getSubjectType())) {
                errors.add("第" + rowNum + "行: 科类[" + dto.getSubjectType()
                        + "]不合法，只允许：物理类/历史类/文科/理科/不分文理");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (!StringUtils.hasText(dto.getLineType())) {
                errors.add("第" + rowNum + "行: 分数线类型不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getLineType().length() > 30) {
                errors.add("第" + rowNum + "行: 分数线类型长度不能超过30");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getScore() == null) {
                errors.add("第" + rowNum + "行: 分数线不能为空");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getScore() < 0 || dto.getScore() > 900) {
                errors.add("第" + rowNum + "行: 分数线[" + dto.getScore() + "]不合法，只允许0-900");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getRankLine() != null && (dto.getRankLine() < 0 || dto.getRankLine() > 9999999)) {
                errors.add("第" + rowNum + "行: 位次线[" + dto.getRankLine() + "]不合法，只允许0-9999999");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }
            if (dto.getCaliber() != null && dto.getCaliber().length() > 20) {
                errors.add("第" + rowNum + "行: 分数线口径长度不能超过20");
                if (errors.size() >= MAX_ERROR_DISPLAY) break;
                continue;
            }

            String businessKey = businessKey(dto.getProvince(), dto.getYear(), dto.getSubjectType(), dto.getLineType());
            if (excelKeys.contains(businessKey)) {
                errors.add("第" + rowNum + "行: Excel内存在重复记录（相同省份、年份、科类、分数线类型）");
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
            ScoreLineImportDTO dto = dataList.get(i);
            try {
                Long deletedId = scoreLineMapper.selectDeletedIdByBusinessKey(
                        dto.getProvince(), dto.getYear(), dto.getSubjectType(), dto.getLineType());
                if (deletedId != null) {
                    ScoreLine deleted = scoreLineMapper.selectByIdIgnoreDeleted(deletedId);
                    if (deleted != null) {
                        deleted.setIsDeleted(false);
                        fillScoreLineGaps(deleted, dto);
                        scoreLineMapper.updateByIdCustom(deleted);
                        updatedCount++;
                        continue;
                    }
                }

                Long existingId = scoreLineMapper.selectIdByBusinessKey(
                        dto.getProvince(), dto.getYear(), dto.getSubjectType(), dto.getLineType());
                if (existingId != null) {
                    ScoreLine existing = scoreLineMapper.selectByIdCustom(existingId);
                    if (existing != null) {
                        boolean changed = fillScoreLineGaps(existing, dto);
                        if (changed) {
                            scoreLineMapper.updateById(existing);
                        }
                        updatedCount++;
                        continue;
                    }
                }

                ScoreLine entity = ScoreLine.builder()
                        .id(SnowflakeIdGenerator.nextId())
                        .province(dto.getProvince())
                        .year(dto.getYear())
                        .subjectType(dto.getSubjectType())
                        .lineType(dto.getLineType())
                        .score(dto.getScore())
                        .rankLine(dto.getRankLine())
                        .caliber(dto.getCaliber())
                        .isDeleted(false)
                        .build();
                scoreLineMapper.insert(entity);
                insertCount++;
            } catch (Exception e) {
                rowErrors.add("第" + rowNum + "行: 保存失败[" + dto.getProvince() + "/" + dto.getYear()
                        + "/" + dto.getSubjectType() + "/" + dto.getLineType() + "]: " + e.getMessage());
                if (rowErrors.size() >= MAX_ERROR_DISPLAY) {
                    break;
                }
            }
        }

        if (!rowErrors.isEmpty()) {
            throw new BusinessException(400, joinErrors(rowErrors));
        }

        log.info("导入分数线数据完成: 新增={}条, 补空/恢复={}条", insertCount, updatedCount);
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

    private void validateSubjectType(String subjectType) {
        if (!SubjectCategoryUtil.ALL.contains(subjectType)) {
            throw new BusinessException(400, "科类只能是：物理类/历史类/文科/理科/不分文理");
        }
    }

    private void assertNotReferenced(String province, Short year, String lineType, String action) {
        if (gaokaoBatchMapper.countActiveByLineType(province, year, lineType) > 0) {
            throw new BusinessException(400,
                    "分数线类型[" + lineType + "]已被批次字典引用，无法" + action + "。请先调整或删除相关批次");
        }
    }

    private boolean fillScoreLineGaps(ScoreLine e, ScoreLineImportDTO dto) {
        boolean changed = false;
        if (e.getScore() == null && dto.getScore() != null) {
            e.setScore(dto.getScore());
            changed = true;
        }
        if (e.getRankLine() == null && dto.getRankLine() != null) {
            e.setRankLine(dto.getRankLine());
            changed = true;
        }
        if (!StringUtils.hasText(e.getCaliber()) && StringUtils.hasText(dto.getCaliber())) {
            e.setCaliber(dto.getCaliber());
            changed = true;
        }
        return changed;
    }

    private ScoreLineListVO convertToListVO(ScoreLine entity) {
        ScoreLineListVO vo = new ScoreLineListVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setYear(entity.getYear());
        vo.setSubjectType(entity.getSubjectType());
        vo.setLineType(entity.getLineType());
        vo.setScore(entity.getScore());
        vo.setRankLine(entity.getRankLine());
        vo.setCaliber(entity.getCaliber());
        vo.setIsDeleted(entity.getIsDeleted());
        return vo;
    }

    private ScoreLineDetailVO convertToDetailVO(ScoreLine entity) {
        ScoreLineDetailVO vo = new ScoreLineDetailVO();
        vo.setId(entity.getId());
        vo.setProvince(entity.getProvince());
        vo.setYear(entity.getYear());
        vo.setSubjectType(entity.getSubjectType());
        vo.setLineType(entity.getLineType());
        vo.setScore(entity.getScore());
        vo.setRankLine(entity.getRankLine());
        vo.setCaliber(entity.getCaliber());
        vo.setIsDeleted(entity.getIsDeleted());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String businessKey(String province, Short year, String subjectType, String lineType) {
        return province + "_" + year + "_" + subjectType + "_" + lineType;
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
