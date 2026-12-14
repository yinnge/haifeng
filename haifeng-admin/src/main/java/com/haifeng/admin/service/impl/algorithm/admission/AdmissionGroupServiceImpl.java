package com.haifeng.admin.service.impl.algorithm.admission;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupAddDTO;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.admin.excel.algorithm.admission.AdmissionImportDTO;
import com.haifeng.admin.service.algorithm.admission.AdmissionGroupService;
import com.haifeng.admin.util.UniversityNameResolver;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupDetailVO;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.common.config.AdmissionYearProperties;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdmissionGroupServiceImpl implements AdmissionGroupService {

    private static final int MAX_EXCEL_UPLOAD_NUMBER = 3000;
    private final AdmissionGroupMapper admissionGroupMapper;
    private final AdmissionMajorScoreMapper admissionMajorScoreMapper;
    private final UniversityMapper universityMapper;
    private final ConstraintDictMapper constraintDictMapper;
    private final PlatformTransactionManager transactionManager;
    private final AdmissionYearProperties admissionYearProperties;

    private static final int MAX_ERROR_DISPLAY = 100;

    @Override
    public IPage<AdmissionGroupListVO> page(AdmissionGroupQueryDTO dto) {
        Page<AdmissionGroup> page = new Page<>(dto.getPage(), dto.getSize());

        IPage<AdmissionGroup> result = admissionGroupMapper.selectPageIgnoreLogicDelete(
                page,
                dto.getIsDeleted(),
                dto.getUniversityName(),
                dto.getYear(),
                dto.getProvince(),
                dto.getRequirementType(),
                dto.getEnrollmentCode(),
                dto.getGroupCode(),
                dto.getGroupName()
        );

        // 批量获取大学名称
        Map<Long, String> universityNameMap = getUniversityNameMap(result.getRecords());

        return result.convert(entity -> convertToListVO(entity, universityNameMap));
    }

    @Override
    public AdmissionGroupDetailVO detail(Integer id) {
        AdmissionGroup entity = admissionGroupMapper.findByIdIgnoreLogicDelete(id);
        if (entity == null) {
            throw new BusinessException(404, "专业组不存在");
        }
        return convertToDetailVO(entity);
    }

    @Override
    public Integer add(AdmissionGroupAddDTO dto) {
        // 通过大学名称查询大学信息（id + cityName）
        University university = getUniversityByName(dto.getUniversityName());

        // 检查唯一约束
        Integer existingId = admissionGroupMapper.selectIdByBusinessKey(
                university.getId(),
                dto.getYear(),
                dto.getProvince(),
                dto.getBatch(),
                dto.getGroupCode()
        );
        if (existingId != null) {
            throw new BusinessException(400, "该专业组已存在（相同大学、年份、省份、批次、组代码）");
        }

        AdmissionGroup entity = new AdmissionGroup();
        entity.setYear(dto.getYear());
        entity.setProvince(dto.getProvince());
        entity.setBatch(dto.getBatch());
        entity.setEnrollmentCode(dto.getEnrollmentCode());
        entity.setGroupCode(dto.getGroupCode());
        entity.setGroupName(dto.getGroupName());
        entity.setSubjects(dto.getSubjects());
        entity.setRequirementType(dto.getRequirementType());
        entity.setDescription(dto.getDescription());
        entity.setUniversityId(university.getId());
        entity.setUniversityName(university.getName());
        entity.setCityName(university.getCityName());
        entity.setIsDeleted(false);

        admissionGroupMapper.insert(entity);
        log.info("新增专业组成功，id={}, universityName={}, cityName={}, groupCode={}",
                entity.getId(), entity.getUniversityName(), entity.getCityName(), entity.getGroupCode());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int update(Integer id, AdmissionGroupAddDTO dto) {
        AdmissionGroup existing = admissionGroupMapper.findByIdIgnoreLogicDelete(id);
        if (existing == null) {
            throw new BusinessException(404, "专业组不存在");
        }

        // 通过大学名称查询大学信息（id + cityName）
        University university = getUniversityByName(dto.getUniversityName());

        // 检查唯一约束（排除自己）
        Integer existingId = admissionGroupMapper.selectIdByBusinessKey(
                university.getId(),
                dto.getYear(),
                dto.getProvince(),
                dto.getBatch(),
                dto.getGroupCode()
        );
        if (existingId != null && !existingId.equals(id)) {
            throw new BusinessException(400, "该专业组已存在（相同大学、年份、省份、批次、组代码）");
        }

        existing.setYear(dto.getYear());
        existing.setProvince(dto.getProvince());
        existing.setBatch(dto.getBatch());
        existing.setEnrollmentCode(dto.getEnrollmentCode());
        existing.setGroupCode(dto.getGroupCode());
        existing.setGroupName(dto.getGroupName());
        existing.setSubjects(dto.getSubjects());
        existing.setRequirementType(dto.getRequirementType());
        existing.setDescription(dto.getDescription());
        existing.setUniversityId(university.getId());
        existing.setUniversityName(university.getName());
        existing.setCityName(university.getCityName());
        int rows = admissionGroupMapper.updateByIdCustom(existing);
        if (rows == 0) {
            throw new BusinessException(500, "更新专业组失败，记录可能已被修改或不存在，请刷新后重试");
        }
        log.info("更新专业组成功，id={}", id);
        return 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Integer id, Boolean isDeleted) {
        AdmissionGroup entity = admissionGroupMapper.findByIdIgnoreLogicDelete(id);
        if (entity == null) {
            throw new BusinessException(404, "专业组不存在");
        }

        admissionGroupMapper.updateIsDeletedById(id, isDeleted);
        log.info("更新专业组状态成功，id={}，isDeleted={}", id, isDeleted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer id) {
        AdmissionGroup entity = admissionGroupMapper.findByIdIgnoreLogicDelete(id);
        if (entity == null) {
            throw new BusinessException(404, "专业组不存在");
        }

        // 物理删除专业组，明细记录由外键 ON DELETE CASCADE 级联物理删除
        int affected = admissionGroupMapper.physicalDeleteById(id);
        if (affected == 0) {
            throw new BusinessException(404, "专业组不存在");
        }
        log.info("物理删除专业组成功，id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }

        // 先软删除关联的明细记录
        admissionMajorScoreMapper.update(null,
                Wrappers.lambdaUpdate(AdmissionMajorScore.class)
                        .set(AdmissionMajorScore::getIsDeleted, true)
                        .in(AdmissionMajorScore::getGroupId, ids)
                        .eq(AdmissionMajorScore::getIsDeleted, false));

        // 再软删除专业组
        int affected = admissionGroupMapper.update(null,
                Wrappers.lambdaUpdate(AdmissionGroup.class)
                        .set(AdmissionGroup::getIsDeleted, true)
                        .in(AdmissionGroup::getId, ids)
                        .eq(AdmissionGroup::getIsDeleted, false));
        log.info("批量软删除专业组成功，请求{}条，实际删除{}条", ids.size(), affected);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchHardDelete(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }

        // 物理批量删除，明细记录由外键 ON DELETE CASCADE 级联物理删除
        int affected = admissionGroupMapper.physicalDeleteBatchIds(ids);
        log.info("批量物理删除专业组成功，请求{}条，实际删除{}条", ids.size(), affected);
    }

    @Override
    public ImportResultVO importData(MultipartFile file) {
        ImportValidationContext ctx = parseAndValidate(file);
        if (!ctx.errors.isEmpty()) {
            throw new BusinessException(400, "数据校验失败：" + joinErrors(ctx.errors));
        }

        // ==================== 3. 第二轮：全量插入（事务内，校验全过后才执行） ====================
        // 插入阶段不再做任何跳过/校验，保证"要么全成功，要么全失败"；
        // 每行写库异常在 doInsert 内带行号收集，统一回滚后抛出。
        final OffsetDateTime now = OffsetDateTime.now();
        int[] counters = new TransactionTemplate(transactionManager).execute(status ->
                doInsert(ctx.dataList, ctx.universityCache, ctx.existingGroupCache, now, ctx.rowNumMap, status));

        int total = ctx.dataList.size();
        int updated = counters[1] + counters[3];
        log.info("导入专业组数据成功，总行数={}, 新增组={}, 补空更新组={}, 新增专业={}, 补空更新专业={}",
                total, counters[0], counters[1], counters[2], counters[3]);
        return ImportResultVO.builder()
                .total(total)
                .success(total)
                .failed(0)
                .updated(updated)
                .errors(Collections.emptyList())
                .build();
    }

    @Override
    public String preValidate(MultipartFile file) {
        ImportValidationContext ctx = parseAndValidate(file);
        return ctx.errors.isEmpty() ? null : joinErrors(ctx.errors);
    }

    /**
     * 解析并全量校验上传文件（事务外，绝不写库）。
     * 抽取自原 importData 的前两步，供 preValidate 与 importData 共用，
     * 保证校验规则一致，且只读一次文件、只查一次库。
     */
    private ImportValidationContext parseAndValidate(MultipartFile file) {
        ImportValidationContext ctx = new ImportValidationContext();
        // ==================== 0. 文件基础校验 ====================
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请上传Excel文件");
        }
        String filename = file.getOriginalFilename();
        if (filename == null) {
            throw new BusinessException(400, "请上传Excel文件（.xlsx或.xls）");
        }
        String lowerName = filename.toLowerCase();
        if (!lowerName.endsWith(".xlsx") && !lowerName.endsWith(".xls")) {
            throw new BusinessException(400, "请上传Excel文件（.xlsx或.xls）");
        }
        // Content-Type 二次校验，防止篡改后缀上传非法文件
        String contentType = file.getContentType();
        if (contentType == null
                || (!contentType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    && !contentType.equals("application/vnd.ms-excel")
                    && !contentType.equals("application/octet-stream"))) {
            throw new BusinessException(400, "文件类型不合法，只允许xlsx或xls");
        }

        // ==================== 1. 解析Excel（事务外，避免长事务持有DB连接） ====================
        List<AdmissionImportDTO> dataList;
        try {
            dataList = EasyExcel.read(file.getInputStream())
                    .head(AdmissionImportDTO.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            log.error("读取Excel文件失败", e);
            throw new BusinessException(400, "读取Excel文件失败: " + e.getMessage());
        }
        if (dataList == null || dataList.isEmpty()) {
            throw new BusinessException(400, "Excel文件中没有数据");
        }
        if (dataList.size() > MAX_EXCEL_UPLOAD_NUMBER) {
            throw new BusinessException(400, "单次导入不能超过3000条记录");
        }

        // ==================== 2. 第一轮：全量校验（事务外，绝不 insert） ====================
        List<String> errors = new ArrayList<>();
        Map<String, University> universityCache = new HashMap<>();
        // 业务键 -> DB中已存在的专业组（null 也会缓存，表示已查过但不存在）
        Map<String, AdmissionGroup> existingGroupCache = new HashMap<>();
        // groupId -> DB中已有专业代码集合
        Map<Integer, Set<String>> existingMajorCodesCache = new HashMap<>();
        // 业务键 -> Excel内已出现专业代码（Excel内去重）
        Map<String, Set<String>> groupMajorCodes = new HashMap<>();
        Map<AdmissionImportDTO, Integer> rowNumMap = new HashMap<>();

        Set<String> validBatches = Set.of("本科批", "提前批", "专科批");
        Set<String> validReqTypes = Set.of("不限", "2选1", "3选1", "必选1", "必选2", "必选3");
        Set<String> validSubjects = Set.of("物理", "化学", "生物", "历史", "地理", "政治", "文科", "理科");
        Set<String> validEduLevels = Set.of("本科", "专科");
        Set<String> validProvinces = Set.of(
                "北京", "天津", "河北", "山西", "内蒙古", "辽宁", "吉林", "黑龙江",
                "上海", "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南",
                "湖北", "湖南", "广东", "广西", "海南", "重庆", "四川", "贵州",
                "云南", "西藏", "陕西", "甘肃", "青海", "宁夏", "新疆"
        );
        // 约束字典中启用中的名称（一次查询，全量行复用；报考限制条件必须命中）
        Set<String> activeConstraintNames = new HashSet<>(constraintDictMapper.selectActiveNames());

        for (int i = 0; i < dataList.size(); i++) {
            int rowNum = i + 2;
            AdmissionImportDTO dto = dataList.get(i);
            rowNumMap.put(dto, rowNum);   // 记录原 Excel 行号，供 phase2 写库异常定位

            // ---- 必填字段 ----
            if (!StringUtils.hasText(dto.getUniversityName())) {
                errors.add("第" + rowNum + "行: 大学名不能为空");
                continue;
            }
            if (dto.getScoreYear() == null) {
                errors.add("第" + rowNum + "行: 分数年份不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getProvince())) {
                errors.add("第" + rowNum + "行: 省份不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getBatch())) {
                errors.add("第" + rowNum + "行: 批次不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getGroupCode())) {
                errors.add("第" + rowNum + "行: 专业组代码不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getMajorCode())) {
                errors.add("第" + rowNum + "行: 专业代码不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getMajorName())) {
                errors.add("第" + rowNum + "行: 专业名称不能为空");
                continue;
            }

            // ---- 字符串长度校验（对齐数据库列长度，超长会绕过校验直接打崩DB）----
            // 必填项已在上一步校验非空，此处统一 trim，避免单元格空格导致枚举误判/落库脏数据
            String uniName = dto.getUniversityName().trim();
            String province = dto.getProvince().trim();
            String batch = dto.getBatch().trim();
            String groupCode = dto.getGroupCode().trim();
            String majorCode = dto.getMajorCode().trim();
            String majorName = dto.getMajorName().trim();
            String reqType = StringUtils.hasText(dto.getRequirementType()) ? dto.getRequirementType().trim() : null;
            String eduLevel = StringUtils.hasText(dto.getEducationLevel()) ? dto.getEducationLevel().trim() : null;
            if (uniName.length() > 50) {
                errors.add("第" + rowNum + "行: 大学名长度不能超过50");
            }
            if (dto.getEnrollmentCode() != null && dto.getEnrollmentCode().length() > 30) {
                errors.add("第" + rowNum + "行: 省招代码长度不能超过30");
            }
            if (groupCode.length() > 30) {
                errors.add("第" + rowNum + "行: 专业组代码长度不能超过30");
            }
            if (dto.getGroupName() != null && dto.getGroupName().length() > 100) {
                errors.add("第" + rowNum + "行: 专业组名称长度不能超过100");
            }
            if (majorCode.length() > 20) {
                errors.add("第" + rowNum + "行: 专业代码长度不能超过20");
            }
            if (majorName.length() > 100) {
                errors.add("第" + rowNum + "行: 专业名称长度不能超过100");
            }
            if (dto.getDuration() != null && dto.getDuration().length() > 20) {
                errors.add("第" + rowNum + "行: 学制长度不能超过20");
            }
            if (dto.getTuition() != null && dto.getTuition().length() > 50) {
                errors.add("第" + rowNum + "行: 学费长度不能超过50");
            }
            if (dto.getGroupDescription() != null && dto.getGroupDescription().length() > 2000) {
                errors.add("第" + rowNum + "行: 专业组简介长度不能超过2000");
            }
            if (dto.getMajorDescription() != null && dto.getMajorDescription().length() > 2000) {
                errors.add("第" + rowNum + "行: 专业简介长度不能超过2000");
            }
            if (dto.getSubjectsStr() != null && dto.getSubjectsStr().length() > 200) {
                errors.add("第" + rowNum + "行: 科目长度不能超过200");
            }
            if (dto.getConstraintsStr() != null && dto.getConstraintsStr().length() > 500) {
                errors.add("第" + rowNum + "行: 报考限制条件长度不能超过500");
            }

            // ---- 报考限制条件：名称必须存在于约束字典（仅启用项）----
            List<String> rowConstraintNames = parseList(dto.getConstraintsStr());
            if (!rowConstraintNames.isEmpty()) {
                List<String> invalidConstraintNames = rowConstraintNames.stream()
                        .filter(name -> !activeConstraintNames.contains(name))
                        .distinct()
                        .collect(Collectors.toList());
                if (!invalidConstraintNames.isEmpty()) {
                    errors.add("第" + rowNum + "行: 报考限制条件["
                            + String.join("、", invalidConstraintNames) + "]不存在或未启用");
                }
            }

            // ---- 分数年份范围 ----
            if (dto.getScoreYear() < 2000 || dto.getScoreYear() > 2100) {
                errors.add("第" + rowNum + "行: 分数年份[" + dto.getScoreYear() + "]不合法，只允许2000-2100");
            }

            // ---- 省份枚举 ----
            if (!validProvinces.contains(province)) {
                errors.add("第" + rowNum + "行: 省份[" + province + "]不合法");
            }

            // ---- 批次枚举 ----
            if (!validBatches.contains(batch)) {
                errors.add("第" + rowNum + "行: 批次[" + batch + "]不合法，只允许：本科批/提前批/专科批");
            }

            // ---- 选科类型枚举 ----
            if (StringUtils.hasText(reqType) && !validReqTypes.contains(reqType)) {
                errors.add("第" + rowNum + "行: 选科类型[" + reqType + "]不合法，只允许：不限/2选1/3选1/必选1/必选2/必选3");
            }

            // ---- 科目枚举与数量 ----
            List<String> subjectsList = new ArrayList<>();
            if (StringUtils.hasText(dto.getSubjectsStr())) {
                String[] subjectArr = dto.getSubjectsStr().split("[,，]");
                for (String subject : subjectArr) {
                    String s = subject.trim();
                    if (StringUtils.hasText(s)) {
                        if (!validSubjects.contains(s)) {
                            errors.add("第" + rowNum + "行: 科目[" + s + "]不合法，只允许：物理/化学/生物/历史/地理/政治/文科/理科");
                        } else {
                            subjectsList.add(s);
                        }
                    }
                }
                if (subjectsList.size() > 6) {
                    errors.add("第" + rowNum + "行: 科目数量不能超过6个");
                }
            }

            // ---- 层次枚举 ----
            if (StringUtils.hasText(eduLevel) && !validEduLevels.contains(eduLevel)) {
                errors.add("第" + rowNum + "行: 层次[" + eduLevel + "]不合法，只允许：本科/专科");
            }

            // ---- 选科类型与科目数量一致性 ----
            if ((subjectsList.contains("文科") || subjectsList.contains("理科")) && subjectsList.size() != 1) {
                errors.add("第" + rowNum + "行: 传统文科或理科必须单独填写，不能与其他科目混填");
            } else if (StringUtils.hasText(reqType) && !subjectsList.isEmpty()) {
                int count = subjectsList.size();
                switch (reqType) {
                    case "不限":
                        break;
                    case "2选1":
                    case "必选2":
                        if (count != 2) {
                            errors.add("第" + rowNum + "行: 选科类型[" + reqType + "]需要2个科目，实际" + count + "个");
                        }
                        break;
                    case "3选1":
                    case "必选3":
                        if (count != 3) {
                            errors.add("第" + rowNum + "行: 选科类型[" + reqType + "]需要3个科目，实际" + count + "个");
                        }
                        break;
                    case "必选1":
                        if (count != 1) {
                            errors.add("第" + rowNum + "行: 选科类型[必选1]需要1个科目，实际" + count + "个");
                        }
                        break;
                }
            }

            // ---- 数值范围校验（对齐数据库类型，防止超限打崩DB）----
            if (dto.getAdmissionCount() != null && (dto.getAdmissionCount() < 0 || dto.getAdmissionCount() > 99999)) {
                errors.add("第" + rowNum + "行: 录取人数范围0-99999");
            }
            if (dto.getMinScore() != null && (dto.getMinScore() < 0 || dto.getMinScore() > 900)) {
                errors.add("第" + rowNum + "行: 最低分范围0-900");
            }
            if (dto.getMaxScore() != null && (dto.getMaxScore() < 0 || dto.getMaxScore() > 900)) {
                errors.add("第" + rowNum + "行: 最高分范围0-900");
            }
            if (dto.getMinRank() != null && (dto.getMinRank() < 0 || dto.getMinRank() > 9999999)) {
                errors.add("第" + rowNum + "行: 最低位次范围0-9999999");
            }
            if (dto.getMaxRank() != null && (dto.getMaxRank() < 0 || dto.getMaxRank() > 9999999)) {
                errors.add("第" + rowNum + "行: 最高位次范围0-9999999");
            }
            if (dto.getAvgRank() != null && (dto.getAvgRank() < 0 || dto.getAvgRank() > 9999999)) {
                errors.add("第" + rowNum + "行: 中位位次范围0-9999999");
            }
            // avgScore 数据库 NUMERIC(6,2)，最大 9999.99
            if (dto.getAvgScore() != null && (dto.getAvgScore().compareTo(BigDecimal.ZERO) < 0
                    || dto.getAvgScore().compareTo(new BigDecimal("9999.99")) > 0)) {
                errors.add("第" + rowNum + "行: 中位分范围0-9999.99");
            }

            // ---- 分数逻辑关系 ----
            if (dto.getMinScore() != null && dto.getMaxScore() != null && dto.getMinScore() > dto.getMaxScore()) {
                errors.add("第" + rowNum + "行: 最低分不能大于最高分");
            }
            if (dto.getMinScore() != null && dto.getAvgScore() != null
                    && dto.getAvgScore().compareTo(new BigDecimal(dto.getMinScore())) < 0) {
                errors.add("第" + rowNum + "行: 中位分不能小于最低分");
            }
            if (dto.getAvgScore() != null && dto.getMaxScore() != null
                    && dto.getAvgScore().compareTo(new BigDecimal(dto.getMaxScore())) > 0) {
                errors.add("第" + rowNum + "行: 中位分不能大于最高分");
            }

            // ---- 位次逻辑关系 ----
            // 位次与分数相反：数字越小越靠前。
            // 「最低位次」= 录取最低分考生的位次（数字最大、排名最靠后）；
            // 「最高位次」= 录取最高分考生的位次（数字最小、排名最靠前）；
            // 「中位位次」居中。故合法关系为：最低位次 >= 中位位次 >= 最高位次。
            if (dto.getMinRank() != null && dto.getMaxRank() != null && dto.getMinRank() < dto.getMaxRank()) {
                errors.add("第" + rowNum + "行: 最低位次不能小于最高位次");
            }
            if (dto.getMinRank() != null && dto.getAvgRank() != null && dto.getMinRank() < dto.getAvgRank()) {
                errors.add("第" + rowNum + "行: 最低位次不能小于中位位次");
            }
            if (dto.getAvgRank() != null && dto.getMaxRank() != null && dto.getAvgRank() < dto.getMaxRank()) {
                errors.add("第" + rowNum + "行: 中位位次不能小于最高位次");
            }

            // ---- 大学名校验 + 缓存（只缓存命中结果，未命中直接报错跳过）----
            // 注意：不可把 null 也 put 进缓存——HashMap.containsKey 对 null 值返回 true，
            // 会让后续同名行跳过本校验分支，拿到 null 后在下游 NPE。
            if (!universityCache.containsKey(uniName)) {
                University university = findUniversity(uniName);
                if (university == null) {
                    errors.add("第" + rowNum + "行: 大学[" + uniName + "]不存在");
                    continue;
                }
                universityCache.put(uniName, university);
            }
            University university = universityCache.get(uniName);

            // ---- 与数据库已有专业代码冲突检查（关键：保证要么全成功要么全失败）----
            // 专业组业务键不再含年份：同一专业组跨年唯一，真实分数年份记在明细 history[].year。
            String groupKey = String.format("%s_%s_%s_%s",
                    uniName, province, batch, groupCode);

            // 查询 DB 中该业务键对应的专业组（带缓存，null 也会缓存表示查过但不存在）
            AdmissionGroup existingGroup = existingGroupCache.get(groupKey);
            if (existingGroup == null && !existingGroupCache.containsKey(groupKey)) {
                existingGroup = admissionGroupMapper.selectOne(
                        Wrappers.lambdaQuery(AdmissionGroup.class)
                                .eq(AdmissionGroup::getUniversityId, university.getId())
                                .eq(AdmissionGroup::getYear, admissionYearProperties.getUnifiedYear())
                                .eq(AdmissionGroup::getProvince, province)
                                .eq(AdmissionGroup::getBatch, batch)
                                .eq(AdmissionGroup::getGroupCode, groupCode)
                                .eq(AdmissionGroup::getIsDeleted, false));
                existingGroupCache.put(groupKey, existingGroup);
            }

            // 若专业组已存在，检查「专业代码 + 分数年份」是否已存在：
            // 同专业不同年份必须放行（history 跨年累积），仅同年同专业才算重复。
            if (existingGroup != null) {
                Integer groupId = existingGroup.getId();
                Set<String> dbMajorYearKeys = existingMajorCodesCache.get(groupId);
                if (dbMajorYearKeys == null) {
                    List<AdmissionMajorScore> existingMajors = admissionMajorScoreMapper.selectList(
                            Wrappers.lambdaQuery(AdmissionMajorScore.class)
                                    .eq(AdmissionMajorScore::getGroupId, groupId)
                                    .eq(AdmissionMajorScore::getIsDeleted, false)
                                    .select(AdmissionMajorScore::getMajorCode, AdmissionMajorScore::getHistory));
                    dbMajorYearKeys = new HashSet<>();
                    for (AdmissionMajorScore em : existingMajors) {
                        for (Integer y : extractHistoryYears(em.getHistory())) {
                            dbMajorYearKeys.add(em.getMajorCode() + "_" + y);
                        }
                    }
                    existingMajorCodesCache.put(groupId, dbMajorYearKeys);
                }
                String majorYearKey = majorCode + "_" + dto.getScoreYear();
                if (dbMajorYearKeys.contains(majorYearKey)) {
                    errors.add("第" + rowNum + "行: 专业代码[" + majorCode + "]在数据库该专业组下"
                            + dto.getScoreYear() + "年数据已存在");
                    continue;
                }
            }

            // ---- Excel 内同组「专业代码 + 分数年份」重复检查 ----
            String majorYearKey = majorCode + "_" + dto.getScoreYear();
            Set<String> excelCodes = groupMajorCodes.computeIfAbsent(groupKey, k -> new HashSet<>());
            if (excelCodes.contains(majorYearKey)) {
                errors.add("第" + rowNum + "行: 专业代码[" + majorCode + "]在"
                        + dto.getScoreYear() + "年同一专业组内重复");
                continue;
            }
            excelCodes.add(majorYearKey);
        }

        ctx.dataList = dataList;
        ctx.errors = errors;
        ctx.universityCache = universityCache;
        ctx.existingGroupCache = existingGroupCache;
        ctx.rowNumMap = rowNumMap;
        return ctx;
    }

    /**
     * 校验上下文：承载解析结果与校验过程中复用的查询缓存，避免 preValidate 与 importData 重复读文件/查库。
     */
    private static class ImportValidationContext {
        List<AdmissionImportDTO> dataList;
        List<String> errors = new ArrayList<>();
        Map<String, University> universityCache = new HashMap<>();
        Map<String, AdmissionGroup> existingGroupCache = new HashMap<>();
        Map<AdmissionImportDTO, Integer> rowNumMap = new HashMap<>();
    }

    /**
     * 执行实际插入：按专业组分组，新建或更新专业组，再全量插入专业明细。
     * 校验阶段已确认无冲突，此处不再 skip。
     * 每行写库（insert/updateById/appendHistory）均包 try-catch，异常带原 Excel 行号收集到 rowErrors；
     * 任一写库失败即标记整批回滚，结束后统一抛出，保证"要么全成功，要么全失败"。
     *
     * @return int[]{groupsCreated, groupsUpdated, majorsCreated, majorsUpdated}
     */
    private int[] doInsert(List<AdmissionImportDTO> dataList,
                           Map<String, University> universityCache,
                           Map<String, AdmissionGroup> existingGroupCache,
                           OffsetDateTime now,
                           Map<AdmissionImportDTO, Integer> rowNumMap,
                           TransactionStatus status) {
        final ObjectMapper objectMapper = new ObjectMapper();
        List<String> rowErrors = new ArrayList<>();
        int groupsCreated = 0;
        int groupsUpdated = 0;
        int majorsCreated = 0;
        int majorsUpdated = 0;

        // 按专业组业务键分组（不含年份：统一年份常量，跨年数据落到同一组的 history）
        Map<String, List<AdmissionImportDTO>> groupedData = new LinkedHashMap<>();
        for (AdmissionImportDTO dto : dataList) {
            String groupKey = String.format("%s_%s_%s_%s",
                    dto.getUniversityName().trim(), dto.getProvince().trim(),
                    dto.getBatch().trim(), dto.getGroupCode().trim());
            groupedData.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(dto);
        }

        for (Map.Entry<String, List<AdmissionImportDTO>> entry : groupedData.entrySet()) {
            List<AdmissionImportDTO> rows = entry.getValue();
            AdmissionImportDTO firstRow = rows.get(0);
            University university = universityCache.get(firstRow.getUniversityName().trim());
            int groupRowNum = rowNumMap.getOrDefault(firstRow, 0);

            // 查询或创建专业组
            AdmissionGroup existingGroup = existingGroupCache.get(entry.getKey());
            Integer groupId;
            if (existingGroup == null) {
                AdmissionGroup group = AdmissionGroup.builder()
                        .universityId(university.getId())
                        .universityName(university.getName())
                    .cityName(university.getCityName())
                    .year(admissionYearProperties.getUnifiedYear())
                    .province(firstRow.getProvince().trim())
                    .batch(firstRow.getBatch().trim())
                    .enrollmentCode(firstRow.getEnrollmentCode())
                    .groupCode(firstRow.getGroupCode().trim())
                        .groupName(StringUtils.hasText(firstRow.getGroupName()) ? firstRow.getGroupName().trim() : firstRow.getGroupCode().trim())
                        .subjects(parseList(firstRow.getSubjectsStr()))
                        .requirementType(StringUtils.hasText(firstRow.getRequirementType()) ? firstRow.getRequirementType().trim() : "不限")
                        .description(firstRow.getGroupDescription())
                        .isDeleted(false)
                        .createdAt(now)
                        .updatedAt(now)
                        .build();
                try {
                    admissionGroupMapper.insert(group);
                    groupId = group.getId();
                    groupsCreated++;
                } catch (Exception e) {
                    status.setRollbackOnly();
                    rowErrors.add("第" + groupRowNum + "行: 专业组保存失败[" + firstRow.getGroupCode() + "]: " + e.getMessage());
                    continue;
                }
            } else {
                groupId = existingGroup.getId();
                if (StringUtils.hasText(firstRow.getEnrollmentCode())) {
                    existingGroup.setEnrollmentCode(firstRow.getEnrollmentCode());
                }
                if (StringUtils.hasText(firstRow.getGroupName())) {
                    existingGroup.setGroupName(firstRow.getGroupName());
                }
                if (StringUtils.hasText(firstRow.getSubjectsStr())) {
                    existingGroup.setSubjects(parseList(firstRow.getSubjectsStr()));
                }
                if (StringUtils.hasText(firstRow.getRequirementType())) {
                    existingGroup.setRequirementType(firstRow.getRequirementType());
                }
                if (StringUtils.hasText(firstRow.getGroupDescription())) {
                    existingGroup.setDescription(firstRow.getGroupDescription());
                }
                existingGroup.setUpdatedAt(now);
                try {
                    admissionGroupMapper.updateById(existingGroup);
                    groupsUpdated++;
                } catch (Exception e) {
                    status.setRollbackOnly();
                    rowErrors.add("第" + groupRowNum + "行: 专业组更新失败[" + firstRow.getGroupCode() + "]: " + e.getMessage());
                    continue;
                }
            }

            // 插入或更新专业明细（history jsonb 追加当年数据）
            for (AdmissionImportDTO row : rows) {
                int majorRowNum = rowNumMap.getOrDefault(row, 0);
                List<String> constraintsList = parseList(row.getConstraintsStr());

                // 构建该分数年份的 history 条目
                Map<String, Object> historyEntry = new LinkedHashMap<>();
                historyEntry.put("year", row.getScoreYear().intValue());
                historyEntry.put("admissionCount", row.getAdmissionCount());
                historyEntry.put("minScore", row.getMinScore());
                historyEntry.put("minRank", row.getMinRank());
                historyEntry.put("avgScore", row.getAvgScore());
                historyEntry.put("avgRank", row.getAvgRank());
                historyEntry.put("maxScore", row.getMaxScore());
                historyEntry.put("maxRank", row.getMaxRank());

                try {
                    // 查找已存在的专业明细
                    AdmissionMajorScore existingMajor = admissionMajorScoreMapper.selectOne(
                            Wrappers.lambdaQuery(AdmissionMajorScore.class)
                                    .eq(AdmissionMajorScore::getGroupId, groupId)
                                    .eq(AdmissionMajorScore::getMajorCode, row.getMajorCode().trim())
                                    .eq(AdmissionMajorScore::getIsDeleted, false));

                    if (existingMajor != null) {
                        // 补空不覆盖：DB 为空且导入有值才补齐静态字段，已有数据保留
                        boolean majorChanged = false;
                        if (StringUtils.hasText(row.getEducationLevel()) && !StringUtils.hasText(existingMajor.getEducationLevel())) {
                            existingMajor.setEducationLevel(row.getEducationLevel());
                            majorChanged = true;
                        }
                        if (StringUtils.hasText(row.getDuration()) && !StringUtils.hasText(existingMajor.getDuration())) {
                            existingMajor.setDuration(row.getDuration());
                            majorChanged = true;
                        }
                        if (StringUtils.hasText(row.getTuition()) && !StringUtils.hasText(existingMajor.getTuition())) {
                            existingMajor.setTuition(row.getTuition());
                            majorChanged = true;
                        }
                        if (StringUtils.hasText(row.getMajorDescription()) && !StringUtils.hasText(existingMajor.getDescription())) {
                            existingMajor.setDescription(row.getMajorDescription());
                            majorChanged = true;
                        }
                        // constraints 是 TEXT[] 数组，空集合陷阱防护：DB 为 null/空数组且导入有值才补
                        if (!isBlankList(constraintsList) && isBlankList(existingMajor.getConstraints())) {
                            existingMajor.setConstraints(constraintsList);
                            majorChanged = true;
                        }
                        if (majorChanged) {
                            existingMajor.setUpdatedAt(now);
                            admissionMajorScoreMapper.updateById(existingMajor);
                            majorsUpdated++;
                        }
                        // 追加 history（按分数年份去重，JSONB 安全；已有同年份数据不覆盖）
                        admissionMajorScoreMapper.appendHistory(
                                existingMajor.getId(),
                                row.getScoreYear().intValue(),
                                historyEntry);
                    } else {
                        // 新建专业明细，history = [当年条目]
                        List<Map<String, Object>> historyArray = new ArrayList<>();
                        historyArray.add(historyEntry);

                        AdmissionMajorScore majorScore = AdmissionMajorScore.builder()
                                .groupId(groupId)
                                .majorCode(row.getMajorCode().trim())
                                .majorName(row.getMajorName().trim())
                                .educationLevel(row.getEducationLevel())
                                .duration(row.getDuration())
                                .tuition(row.getTuition())
                                .description(row.getMajorDescription())
                                .history(historyArray)
                                .constraints(constraintsList)
                                .createdAt(now)
                                .updatedAt(now)
                                .build();
                        admissionMajorScoreMapper.insert(majorScore);
                        majorsCreated++;
                    }
                } catch (Exception e) {
                    status.setRollbackOnly();
                    rowErrors.add("第" + majorRowNum + "行: 专业明细保存失败[" + row.getMajorCode() + "]: " + e.getMessage());
                }
            }
        }

        if (!rowErrors.isEmpty()) {
            throw new BusinessException(400, joinErrors(rowErrors));
        }
        return new int[]{groupsCreated, groupsUpdated, majorsCreated, majorsUpdated};
    }

    /**
     * 将逗号分隔字符串解析为列表
     */
    private List<String> parseList(String str) {
        List<String> result = new ArrayList<>();
        if (StringUtils.hasText(str)) {
            String[] arr = str.split("[,，]");
            for (String s : arr) {
                if (StringUtils.hasText(s.trim())) {
                    result.add(s.trim());
                }
            }
        }
        return result;
    }

    /**
     * 从明细 history jsonb 中解析出已有的分数年份集合。
     * history 经 JsonbTypeHandler(raw List.class) 读出为 List&lt;Map&gt;，用 ObjectMapper 转出 year。
     */
    private Set<Integer> extractHistoryYears(Object history) {
        Set<Integer> years = new HashSet<>();
        if (!(history instanceof List) || ((List<?>) history).isEmpty()) {
            return years;
        }
        ObjectMapper om = new ObjectMapper();
        for (Object item : (List<?>) history) {
            try {
                Map<?, ?> m = item instanceof Map
                        ? (Map<?, ?>) item
                        : om.convertValue(item, Map.class);
                Object y = m.get("year");
                if (y instanceof Number) {
                    years.add(((Number) y).intValue());
                } else if (y != null) {
                    years.add(Integer.parseInt(y.toString()));
                }
            } catch (Exception e) {
                log.warn("解析 history 年份失败，跳过该条: {}", e.getMessage());
            }
        }
        return years;
    }

    /**
     * 判断集合是否为空（null 或空列表），用于 JSONB/数组字段的补空不覆盖判空
     */
    private boolean isBlankList(List<?> list) {
        return list == null || list.isEmpty();
    }

    /**
     * 错误列表统一截断：超过 MAX_ERROR_DISPLAY 条时提示总数，避免 msg 过长。
     */
    private String joinErrors(List<String> errors) {
        if (errors == null || errors.isEmpty()) return null;
        int shown = Math.min(errors.size(), MAX_ERROR_DISPLAY);
        String joined = String.join("; ", errors.subList(0, shown));
        if (errors.size() > MAX_ERROR_DISPLAY) {
            joined += "; ...仅显示前" + MAX_ERROR_DISPLAY + "条，共" + errors.size() + "行存在错误";
        }
        return joined;
    }

    /**
     * 按大学名查找：先精确匹配，未命中时由公共工具兼容中英文括号差异。
     * 结果由调用方 universityCache 按原始名字缓存，不会因降级重试重复查库。
     */
    private University findUniversity(String name) {
        return UniversityNameResolver.resolve(name, universityMapper::selectIdAndCityByName);
    }

    @Override
    public Integer recalcAll() {
        Integer count = admissionGroupMapper.recalcAllGroups();
        log.info("全量重算聚合数据完成，处理专业组数量={}", count);
        return count;
    }

    /**
     * 通过大学名称查询大学信息（id + cityName）
     */
    private University getUniversityByName(String universityName) {
        if (!StringUtils.hasText(universityName)) {
            throw new BusinessException(400, "大学名称不能为空");
        }
        University university = findUniversity(universityName.trim());
        if (university == null) {
            throw new BusinessException(400, "大学[" + universityName + "]不存在或已禁用");
        }
        return university;
    }

    private Map<Long, String> getUniversityNameMap(List<AdmissionGroup> records) {
        if (records == null || records.isEmpty()) {
            return new HashMap<>();
        }

        Set<Long> universityIds = records.stream()
                .map(AdmissionGroup::getUniversityId)
                .collect(Collectors.toSet());

        LambdaQueryWrapper<University> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(University::getId, universityIds)
               .select(University::getId, University::getName);
        List<University> universities = universityMapper.selectList(wrapper);

        return universities.stream()
                .collect(Collectors.toMap(University::getId, University::getName));
    }

    private AdmissionGroupListVO convertToListVO(AdmissionGroup entity, Map<Long, String> universityNameMap) {
        AdmissionGroupListVO vo = new AdmissionGroupListVO();
        vo.setId(entity.getId());
        vo.setUniversityId(entity.getUniversityId());
        vo.setUniversityName(entity.getUniversityName());
        vo.setCityName(entity.getCityName());
        vo.setYear(entity.getYear());
        vo.setProvince(entity.getProvince());
        vo.setBatch(entity.getBatch());
        vo.setEnrollmentCode(entity.getEnrollmentCode());
        vo.setGroupCode(entity.getGroupCode());
        vo.setGroupName(entity.getGroupName());
        vo.setSubjects(entity.getSubjects());
        vo.setRequirementType(entity.getRequirementType());
        vo.setMajorCount(entity.getMajorCount());
        vo.setAdmissionCount(entity.getAdmissionCount());
        vo.setMinScore(entity.getMinScore());
        vo.setMinRank(entity.getMinRank());
        vo.setAvgScore(entity.getAvgScore());
        vo.setIsDeleted(entity.getIsDeleted());
        // 优先使用冗余字段，兼容旧数据
        if (!StringUtils.hasText(vo.getUniversityName())) {
            vo.setUniversityName(universityNameMap.get(entity.getUniversityId()));
        }
        return vo;
    }

    private AdmissionGroupDetailVO convertToDetailVO(AdmissionGroup entity) {
        AdmissionGroupDetailVO vo = new AdmissionGroupDetailVO();
        vo.setId(entity.getId());
        vo.setUniversityId(entity.getUniversityId());
        vo.setUniversityName(entity.getUniversityName());
        vo.setCityName(entity.getCityName());
        vo.setYear(entity.getYear());
        vo.setProvince(entity.getProvince());
        vo.setBatch(entity.getBatch());
        vo.setEnrollmentCode(entity.getEnrollmentCode());
        vo.setGroupCode(entity.getGroupCode());
        vo.setGroupName(entity.getGroupName());
        vo.setSubjects(entity.getSubjects());
        vo.setRequirementType(entity.getRequirementType());
        vo.setDescription(entity.getDescription());
        vo.setMajorCount(entity.getMajorCount());
        vo.setCategoryCount(entity.getCategoryCount());
        vo.setAdmissionCount(entity.getAdmissionCount());
        vo.setMinScore(entity.getMinScore());
        vo.setMinRank(entity.getMinRank());
        vo.setAvgScore(entity.getAvgScore());
        vo.setAvgRank(entity.getAvgRank());
        vo.setMaxScore(entity.getMaxScore());
        vo.setMaxRank(entity.getMaxRank());
        vo.setHistory(entity.getHistory() instanceof List
                ? new ArrayList<>((List<?>) entity.getHistory())
                : Collections.emptyList());
        vo.setIsDeleted(entity.getIsDeleted());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());

        // 兼容旧数据：如果冗余字段为空，从大学表查询
        if (!StringUtils.hasText(vo.getUniversityName()) || !StringUtils.hasText(vo.getCityName())) {
            University university = universityMapper.selectById(entity.getUniversityId());
            if (university != null) {
                if (!StringUtils.hasText(vo.getUniversityName())) {
                    vo.setUniversityName(university.getName());
                }
                if (!StringUtils.hasText(vo.getCityName())) {
                    vo.setCityName(university.getCityName());
                }
            }
        }

        return vo;
    }
}
