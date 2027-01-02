package com.haifeng.admin.service.impl.algorithm.admission;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.exception.ExcelDataConvertException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupAddDTO;
import com.haifeng.admin.dto.algorithm.admission.AdmissionGroupQueryDTO;
import com.haifeng.admin.excel.algorithm.admission.AdmissionImportDTO;
import com.haifeng.admin.excel.algorithm.admission.AdmissionTuitionExcelConverter;
import com.haifeng.admin.service.algorithm.admission.AdmissionGroupService;
import com.haifeng.admin.util.UniversityNameResolver;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupDetailVO;
import com.haifeng.admin.vo.algorithm.admission.AdmissionGroupListVO;
import com.haifeng.admin.vo.major.ImportResultVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.entity.algorithm.PlanTypeDict;
import com.haifeng.common.entity.major.Major;
import com.haifeng.common.entity.university.University;
import com.haifeng.common.enums.ReformModelEnum;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.AdmissionGroupMapper;
import com.haifeng.common.mapper.algorithm.AdmissionMajorScoreMapper;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.mapper.algorithm.PlanTypeDictMapper;
import com.haifeng.common.mapper.major.MajorMapper;
import com.haifeng.common.mapper.university.UniversityMapper;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import com.haifeng.common.service.algorithm.matcher.AdmissionSubjectRequirementValidator;
import com.haifeng.common.util.SubjectCategoryUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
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
    private final MajorMapper majorMapper;
    private final PlanTypeDictMapper planTypeDictMapper;
    private final PlatformTransactionManager transactionManager;
    private final AdmissionGroupConfigService admissionGroupConfigService;
    /** common 端的改革字典查询（带进程内缓存），用于校验科类与省份改革模式一致 */
    private final ProvinceReformService provinceReformService;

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
                dto.getSubjectType(),
                dto.getRequirementType(),
                dto.getEnrollmentCode(),
                dto.getGroupCode(),
                dto.getGroupName(),
                dto.getPlanType()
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
        String subjectType = validateSubjectType(dto.getSubjectType(), dto.getProvince(), dto.getYear());
        String planType = validatePlanType(dto.getPlanType());

        // 检查唯一约束
        Integer existingId = admissionGroupMapper.selectIdByBusinessKey(
                university.getId(),
                dto.getYear(),
                dto.getProvince(),
                dto.getBatch(),
                subjectType,
                dto.getGroupCode()
        );
        if (existingId != null) {
            throw new BusinessException(400, "该专业组已存在（相同大学、年份、省份、批次、科类、组代码）");
        }

        AdmissionGroup entity = new AdmissionGroup();
        entity.setYear(dto.getYear());
        entity.setProvince(dto.getProvince());
        entity.setBatch(dto.getBatch());
        entity.setSubjectType(subjectType);
        entity.setEnrollmentCode(dto.getEnrollmentCode());
        entity.setGroupCode(dto.getGroupCode());
        entity.setGroupName(dto.getGroupName());
        entity.setPlanType(planType);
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
        String subjectType = validateSubjectType(dto.getSubjectType(), dto.getProvince(), dto.getYear());
        String planType = validatePlanType(dto.getPlanType());

        // 检查唯一约束（排除自己）
        Integer existingId = admissionGroupMapper.selectIdByBusinessKey(
                university.getId(),
                dto.getYear(),
                dto.getProvince(),
                dto.getBatch(),
                subjectType,
                dto.getGroupCode()
        );
        if (existingId != null && !existingId.equals(id)) {
            throw new BusinessException(400, "该专业组已存在（相同大学、年份、省份、批次、科类、组代码）");
        }

        existing.setYear(dto.getYear());
        existing.setProvince(dto.getProvince());
        existing.setBatch(dto.getBatch());
        existing.setSubjectType(subjectType);
        existing.setEnrollmentCode(dto.getEnrollmentCode());
        existing.setGroupCode(dto.getGroupCode());
        existing.setGroupName(dto.getGroupName());
        existing.setPlanType(planType);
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
    @Transactional
    public void clearAll() {
        // 同一条 TRUNCATE 语句截断两表（明细表外键引用专业组表），并重置自增序列；
        // 志愿表/收藏等存的是快照软引用，不设外键，不受影响。
        admissionGroupMapper.truncateAll();
        log.warn("专业组数据已全量清空（含专业明细 t_admission_major_score，自增序列已重置）");
    }

    @Override
    public ImportResultVO importData(MultipartFile file) {
        ImportValidationContext ctx = parseAndValidate(file);
        if (!ctx.errors.isEmpty()) {
            throw new BusinessException(400, "数据校验失败：" + joinErrors(ctx.errors));
        }

        // ==================== 3. 第二轮：事务内写入，校验全过后才执行 ====================
        final OffsetDateTime now = OffsetDateTime.now();
        int[] counters = new TransactionTemplate(transactionManager).execute(status -> doInsert(ctx, now, status));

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
        ImportValidationContext ctx = new ImportValidationContext(admissionGroupConfigService.get());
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

        validateImportHeader(file);

        // ==================== 1. 解析Excel（事务外，避免长事务持有DB连接） ====================
        List<AdmissionImportDTO> dataList;
        try {
            dataList = EasyExcel.read(file.getInputStream())
                    .head(AdmissionImportDTO.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            if (e instanceof ExcelDataConvertException conversion
                    && conversion.getExcelContentProperty() != null
                    && conversion.getExcelContentProperty().getConverter() instanceof AdmissionTuitionExcelConverter) {
                ctx.errors.add("第" + (conversion.getRowIndex() + 1) + "行: "
                        + AdmissionTuitionExcelConverter.INVALID_MESSAGE);
                return ctx;
            }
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
        // groupId -> 已有「专业代码 + 分数年份」及计划数状态
        Map<Integer, Map<String, ExistingMajorYear>> existingMajorYearsCache = new HashMap<>();
        // 业务键 -> Excel内已出现专业代码（Excel内去重）
        Map<String, Set<String>> groupMajorCodes = new HashMap<>();
        // 业务键 -> Excel内已出现的招生类型（同一专业组只能有一个类型）
        Map<String, String> groupPlanTypes = new HashMap<>();
        Map<AdmissionImportDTO, Integer> rowNumMap = new HashMap<>();

        Set<String> validEduLevels = Set.of("本科", "专科");
        Set<String> validProvinces = Set.of(
                "北京", "天津", "河北", "山西", "内蒙古", "辽宁", "吉林", "黑龙江",
                "上海", "江苏", "浙江", "安徽", "福建", "江西", "山东", "河南",
                "湖北", "湖南", "广东", "广西", "海南", "重庆", "四川", "贵州",
                "云南", "西藏", "陕西", "甘肃", "青海", "宁夏", "新疆"
        );
        // 约束字典中启用中的名称（一次查询，全量行复用；报考限制条件必须命中）
        Set<String> activeConstraintNames = new HashSet<>(constraintDictMapper.selectActiveNames());
        // 招生类型启用中的名称（一次查询，全量行复用）
        Set<String> activePlanTypes = new HashSet<>(planTypeDictMapper.selectActivePlanTypes());
        // 专业库标准名白名单：二级专业列必须精确命中，挡住 AI 幻觉出的假专业名。
        // 只 trim、不做括号转换：写入值须精确等于 t_major.major_name，否则查组 && 匹配不到。
        Set<String> validMajorNames = majorMapper.selectList(
                        new LambdaQueryWrapper<Major>()
                                .select(Major::getMajorName)
                                .eq(Major::getStatus, (short) 1))
                .stream()
                .map(Major::getMajorName)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .collect(Collectors.toSet());

        for (int i = 0; i < dataList.size(); i++) {
            int rowNum = i + 2;
            AdmissionImportDTO dto = dataList.get(i);
            rowNumMap.put(dto, rowNum);   // 记录原 Excel 行号，供 phase2 写库异常定位

            // 二级专业解析结果单独缓存：DTO 是 rowNumMap 的 key，绝不在其上 set 值（否则 hashCode 变化）
            List<String> secondaryMajors = resolveSecondaryMajors(dto.getSecondaryMajors(), validMajorNames, rowNum);
            if (!secondaryMajors.isEmpty()) {
                ctx.extraMajorNamesCache.put(dto, secondaryMajors);
            }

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
            if (!StringUtils.hasText(dto.getSubjectType())) {
                errors.add("第" + rowNum + "行: 科类不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getGroupCode())) {
                errors.add("第" + rowNum + "行: 专业组代码不能为空");
                continue;
            }
            if (!StringUtils.hasText(dto.getPlanType())) {
                errors.add("第" + rowNum + "行: 招生类型不能为空");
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
            String subjectType = dto.getSubjectType().trim();
            String groupCode = dto.getGroupCode().trim();
            String planType = dto.getPlanType().trim();
            String majorCode = dto.getMajorCode().trim();
            String majorName = dto.getMajorName().trim();
            String reqType = StringUtils.hasText(dto.getRequirementType()) ? dto.getRequirementType().trim() : null;
            String eduLevel = StringUtils.hasText(dto.getEducationLevel()) ? dto.getEducationLevel().trim() : null;
            if (uniName.length() > 50) {
                errors.add("第" + rowNum + "行: 大学名长度不能超过50");
            }
            if (batch.length() > 50) {
                errors.add("第" + rowNum + "行: 批次长度不能超过50");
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
            if (planType.length() > 50) {
                errors.add("第" + rowNum + "行: 招生类型长度不能超过50");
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

            // ---- 招生类型：必须命中启用字典 ----
            if (!activePlanTypes.contains(planType)) {
                errors.add("第" + rowNum + "行: 招生类型[" + planType + "]不存在或未启用");
            }

            // ---- 分数年份范围 ----
            if (dto.getScoreYear() < 2000 || dto.getScoreYear() > 2100) {
                errors.add("第" + rowNum + "行: 分数年份[" + dto.getScoreYear() + "]不合法，只允许2000-2100");
            }

            // ---- 省份枚举 ----
            if (!validProvinces.contains(province)) {
                errors.add("第" + rowNum + "行: 省份[" + province + "]不合法");
            }

            // 批次支持自定义，仅校验非空与长度（对齐 t_admission_group.batch varchar(50)）

            // ---- 科类枚举 + 与该省该分数年份改革模式一致 ----
            // 省份/年份本身不合法时只校验枚举，避免按"传统文理"兜底给出误导性提示
            boolean provinceYearValid = validProvinces.contains(province)
                    && dto.getScoreYear() >= 2000 && dto.getScoreYear() <= 2100;
            String categoryError = provinceYearValid
                    ? subjectTypeError(subjectType, province, dto.getScoreYear())
                    : (SubjectCategoryUtil.ALL.contains(subjectType) ? null
                        : "科类[" + subjectType + "]不合法，只允许：物理类/历史类/文科/理科/不分文理");
            if (categoryError != null) {
                errors.add("第" + rowNum + "行: " + categoryError);
            }
            // 导入按分数年份校验原始科类，写入专业组时归一到统一年份的改革模式口径，
            // 避免 2024 传统文理数据挂在统一年份 2026 的物理类/历史类专业组下却在 C 端不可见。
            String groupSubjectType = subjectType;
            if (categoryError == null && provinceYearValid) {
                groupSubjectType = SubjectCategoryUtil.normalizeToReformModel(
                        subjectType, targetReformModel(ctx, province));
                if (groupSubjectType == null) {
                    groupSubjectType = subjectType;
                }
            }
            ctx.groupSubjectTypeByRow.put(dto, groupSubjectType);

            // ---- 选科要求（明细级：统一 7 门科目池含技术 + 类型与科目数一致性，全省份同口径）----
            String subjectError = AdmissionSubjectRequirementValidator.validateForImport(
                    reqType, parseList(dto.getSubjectsStr()));
            if (subjectError != null) {
                errors.add("第" + rowNum + "行: " + subjectError);
            }

            // ---- 层次枚举 ----
            if (StringUtils.hasText(eduLevel) && !validEduLevels.contains(eduLevel)) {
                errors.add("第" + rowNum + "行: 层次[" + eduLevel + "]不合法，只允许：本科/专科");
            }

            // ---- 数值范围校验（对齐数据库类型，防止超限打崩DB）----
            if (dto.getAdmissionCount() != null && (dto.getAdmissionCount() < 0 || dto.getAdmissionCount() > 99999)) {
                errors.add("第" + rowNum + "行: 录取人数范围0-99999");
            }
            if (dto.getEnrollmentCount() != null && (dto.getEnrollmentCount() < 0 || dto.getEnrollmentCount() > 99999)) {
                errors.add("第" + rowNum + "行: 招生人数范围0-99999");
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
            // 导入分组键不含分数年份：统一组年份来自本次操作的快照，真实年份记在明细 history[].year。
            // 科类必须进业务键：同一院校物理类/历史类可能用相同组代码，不含科类会被合并成一组。
            String groupKey = buildGroupKey(uniName, province, batch, groupSubjectType, groupCode);

            // 同一业务键（同一专业组）的多行招生类型必须一致
            String firstPlanType = groupPlanTypes.putIfAbsent(groupKey, planType);
            if (firstPlanType != null && !firstPlanType.equals(planType)) {
                errors.add("第" + rowNum + "行: 同一专业组招生类型不一致[" + firstPlanType + "/" + planType + "]");
            }

            // 查询 DB 中该业务键对应的专业组（带缓存，null 也会缓存表示查过但不存在）
            AdmissionGroup existingGroup = existingGroupCache.get(groupKey);
            if (existingGroup == null && !existingGroupCache.containsKey(groupKey)) {
                existingGroup = admissionGroupMapper.selectOne(
                        Wrappers.lambdaQuery(AdmissionGroup.class)
                                .eq(AdmissionGroup::getUniversityId, university.getId())
                                .eq(AdmissionGroup::getYear, ctx.configSnapshot.unifiedYear())
                                .eq(AdmissionGroup::getProvince, province)
                                .eq(AdmissionGroup::getBatch, batch)
                                .eq(AdmissionGroup::getSubjectType, groupSubjectType)
                                .eq(AdmissionGroup::getGroupCode, groupCode)
                                .eq(AdmissionGroup::getIsDeleted, false));
                existingGroupCache.put(groupKey, existingGroup);
            }

            // 同专业不同年份照常追加；同年仅允许补齐尚未填写的计划人数。
            String majorYearKey = majorCode + "_" + dto.getScoreYear();
            if (existingGroup != null) {
                ExistingMajorYear existingYear = existingMajorYearsCache
                        .computeIfAbsent(existingGroup.getId(), this::indexExistingMajorYears)
                        .get(majorYearKey);
                if (existingYear != null) {
                    if (dto.getEnrollmentCount() == null || existingYear.hasEnrollmentCount()) {
                        errors.add("第" + rowNum + "行: 专业代码[" + majorCode + "]在数据库该专业组下"
                                + dto.getScoreYear() + "年数据已存在");
                        continue;
                    }
                    ctx.enrollmentBackfills.put(dto, existingYear.majorId());
                }
            }

            // ---- Excel 内同组「专业代码 + 分数年份」重复检查 ----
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
     * 校验上下文：保留本次操作的配置快照、解析结果和查询缓存，供校验和写入复用。
     */
    private static class ImportValidationContext {
        final AdmissionGroupConfigService.Snapshot configSnapshot;
        List<AdmissionImportDTO> dataList;
        List<String> errors = new ArrayList<>();
        Map<String, University> universityCache = new HashMap<>();
        Map<String, AdmissionGroup> existingGroupCache = new HashMap<>();
        Map<AdmissionImportDTO, Integer> rowNumMap = new HashMap<>();
        /** 行 -> 二级专业合法名列表（幻觉名已丢弃）。DTO 作 key，校验阶段不得改其字段。 */
        Map<AdmissionImportDTO, List<String>> extraMajorNamesCache = new HashMap<>();
        /** 省份 -> 统一年份对应的改革模式（校验阶段按省缓存，避免逐行查询）。 */
        final Map<String, String> targetReformModels = new HashMap<>();
        /** 行 -> 归一后的专业组科类（DTO 字段保持 Excel 原值作 key，不修改）。 */
        final Map<AdmissionImportDTO, String> groupSubjectTypeByRow = new HashMap<>();
        /** 仅补计划的行 -> 校验时匹配的明细 ID。 */
        final Map<AdmissionImportDTO, Integer> enrollmentBackfills = new HashMap<>();

        ImportValidationContext(AdmissionGroupConfigService.Snapshot configSnapshot) {
            this.configSnapshot = configSnapshot;
        }
    }

    /**
     * 按专业组写入普通导入行；同年补计划行只更新明细 history 的计划人数。
     * 任一写库失败即标记整批回滚，汇总原 Excel 行号后统一抛出。
     *
     * @return int[]{groupsCreated, groupsUpdated, majorsCreated, majorsUpdated}
     */
    private int[] doInsert(ImportValidationContext ctx, OffsetDateTime now, TransactionStatus status) {
        List<String> rowErrors = new ArrayList<>();
        int groupsCreated = 0;
        int groupsUpdated = 0;
        int majorsCreated = 0;
        int majorsUpdated = 0;

        // 按专业组业务键分组（本批的组年份固定，跨年数据落到同一组的 history）
        Map<String, List<AdmissionImportDTO>> groupedData = new LinkedHashMap<>();
        for (AdmissionImportDTO dto : ctx.dataList) {
            String groupKey = buildGroupKey(dto.getUniversityName().trim(), dto.getProvince().trim(),
                    dto.getBatch().trim(), groupSubjectType(ctx, dto), dto.getGroupCode().trim());
            groupedData.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(dto);
        }

        for (Map.Entry<String, List<AdmissionImportDTO>> entry : groupedData.entrySet()) {
            List<AdmissionImportDTO> rows = entry.getValue();
            // 混合导入也只能用普通行更新专业组信息，不能读补计划行的字段。
            AdmissionImportDTO firstRow = rows.stream()
                    .filter(row -> !ctx.enrollmentBackfills.containsKey(row))
                    .findFirst().orElse(rows.get(0));
            University university = ctx.universityCache.get(firstRow.getUniversityName().trim());
            int groupRowNum = ctx.rowNumMap.getOrDefault(firstRow, 0);

            // 查询或创建专业组
            AdmissionGroup existingGroup = ctx.existingGroupCache.get(entry.getKey());
            Integer groupId = existingGroup == null ? null : existingGroup.getId();
            if (existingGroup == null) {
                AdmissionGroup group = AdmissionGroup.builder()
                        .universityId(university.getId())
                        .universityName(university.getName())
                    .cityName(university.getCityName())
                    .year(ctx.configSnapshot.unifiedYear())
                    .province(firstRow.getProvince().trim())
                    .batch(firstRow.getBatch().trim())
                    .subjectType(groupSubjectType(ctx, firstRow))
                    .enrollmentCode(firstRow.getEnrollmentCode())
                    .groupCode(firstRow.getGroupCode().trim())
                        .groupName(StringUtils.hasText(firstRow.getGroupName()) ? firstRow.getGroupName().trim() : firstRow.getGroupCode().trim())
                        .planType(firstRow.getPlanType().trim())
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
            } else if (!ctx.enrollmentBackfills.containsKey(firstRow)) {
                if (StringUtils.hasText(firstRow.getEnrollmentCode())) {
                    existingGroup.setEnrollmentCode(firstRow.getEnrollmentCode());
                }
                if (StringUtils.hasText(firstRow.getGroupName())) {
                    existingGroup.setGroupName(firstRow.getGroupName());
                }
                if (StringUtils.hasText(firstRow.getGroupDescription())) {
                    existingGroup.setDescription(firstRow.getGroupDescription());
                }
                existingGroup.setPlanType(firstRow.getPlanType().trim());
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

            for (AdmissionImportDTO row : rows) {
                int majorRowNum = ctx.rowNumMap.getOrDefault(row, 0);
                try {
                    Integer backfillId = ctx.enrollmentBackfills.get(row);
                    if (backfillId != null) {
                        int affected = admissionMajorScoreMapper.fillMissingEnrollmentCount(
                                backfillId, groupId, row.getMajorCode().trim(), row.getScoreYear().intValue(),
                                row.getEnrollmentCount());
                        if (affected != 1) {
                            throw new BusinessException(400, row.getScoreYear() + "年数据已变更或计划人数已存在，请重新校验");
                        }
                        majorsUpdated++;
                        continue;
                    }

                    List<String> constraintsList = parseList(row.getConstraintsStr());
                    AdmissionSubjectRequirementValidator.Validated rowRequirement =
                            normalizeSelectionRequirement(ctx, row,
                                    AdmissionSubjectRequirementValidator.validate(
                                            row.getRequirementType(), parseList(row.getSubjectsStr())));
                    Map<String, Object> historyEntry = new LinkedHashMap<>();
                    historyEntry.put("year", row.getScoreYear().intValue());
                    // 留痕原始科类：Excel 可能是旧高考的文科/理科，专业组科类已归一到统一年份口径
                    historyEntry.put("subjectType", row.getSubjectType().trim());
                    historyEntry.put("admissionCount", row.getAdmissionCount());
                    if (row.getEnrollmentCount() != null) {
                        historyEntry.put("enrollmentCount", row.getEnrollmentCount());
                    }
                    historyEntry.put("minScore", row.getMinScore());
                    historyEntry.put("minRank", row.getMinRank());
                    historyEntry.put("avgScore", row.getAvgScore());
                    historyEntry.put("avgRank", row.getAvgRank());
                    historyEntry.put("maxScore", row.getMaxScore());
                    historyEntry.put("maxRank", row.getMaxRank());

                    // 静态字段补空不读取 history，避免写回过期历史覆盖并发补计划。
                    AdmissionMajorScore existingMajor = admissionMajorScoreMapper.selectOne(
                            Wrappers.lambdaQuery(AdmissionMajorScore.class)
                                    .eq(AdmissionMajorScore::getGroupId, groupId)
                                    .eq(AdmissionMajorScore::getMajorCode, row.getMajorCode().trim())
                                    .eq(AdmissionMajorScore::getIsDeleted, false)
                                    .select(AdmissionMajorScore::getId, AdmissionMajorScore::getEducationLevel,
                                            AdmissionMajorScore::getDuration, AdmissionMajorScore::getTuition,
                                            AdmissionMajorScore::getDescription, AdmissionMajorScore::getExtraMajorNames,
                                            AdmissionMajorScore::getConstraints, AdmissionMajorScore::getSubjects,
                                            AdmissionMajorScore::getRequirementType));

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
                        if (row.getTuition() != null && existingMajor.getTuition() == null) {
                            existingMajor.setTuition(row.getTuition());
                            majorChanged = true;
                        }
                        if (StringUtils.hasText(row.getMajorDescription()) && !StringUtils.hasText(existingMajor.getDescription())) {
                            existingMajor.setDescription(row.getMajorDescription());
                            majorChanged = true;
                        }
                        // 二级专业：TEXT[] 补空不覆盖；DB 为 null/空且本次解析有合法名才补
                        List<String> secondaryMajors = ctx.extraMajorNamesCache.get(row);
                        if (!isBlankList(secondaryMajors) && isBlankList(existingMajor.getExtraMajorNames())) {
                            existingMajor.setExtraMajorNames(secondaryMajors);
                            majorChanged = true;
                        }
                        // constraints 是 TEXT[] 数组，空集合陷阱防护：DB 为 null/空数组且导入有值才补
                        if (!isBlankList(constraintsList) && isBlankList(existingMajor.getConstraints())) {
                            existingMajor.setConstraints(constraintsList);
                            majorChanged = true;
                        }
                        // 新高考专业组下旧的文科/理科标记只是传统科类标记，不是选科要求；
                        // 不清掉会继续被 APP_GROUP_SUBJECT_MATCH 的旧分支拦截。
                        if (!isTraditionalReformModel(targetReformModel(ctx, row.getProvince().trim()))
                                && isLegacyCategoryMarker(existingMajor.getSubjects())) {
                            existingMajor.setSubjects(List.of());
                            existingMajor.setRequirementType("不限");
                            majorChanged = true;
                        }
                        // 选科要求补空不覆盖：DB 的「不限」/空数组视为未设置，仅原为空且导入有值时补齐；
                        // 合并后仍须满足统一校验口径，否则保持原值不动。
                        List<String> mergedSubjects = isBlankList(existingMajor.getSubjects())
                                ? rowRequirement.subjects() : existingMajor.getSubjects();
                        String mergedReqType = isBlankRequirementType(existingMajor.getRequirementType())
                                ? rowRequirement.requirementType() : existingMajor.getRequirementType();
                        if (AdmissionSubjectRequirementValidator.validateForImport(mergedReqType, mergedSubjects) == null) {
                            if (!rowRequirement.subjects().isEmpty() && isBlankList(existingMajor.getSubjects())) {
                                existingMajor.setSubjects(rowRequirement.subjects());
                                majorChanged = true;
                            }
                            if (!"不限".equals(rowRequirement.requirementType())
                                    && isBlankRequirementType(existingMajor.getRequirementType())) {
                                existingMajor.setRequirementType(rowRequirement.requirementType());
                                majorChanged = true;
                            }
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
                                .extraMajorNames(ctx.extraMajorNamesCache.get(row))
                                .history(historyArray)
                                .constraints(constraintsList)
                                .subjects(rowRequirement.subjects())
                                .requirementType(rowRequirement.requirementType())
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
     * 解析"二级专业"列：中英文逗号分隔，元素去首尾空格后须精确命中专业库白名单。
     * <p>
     * 不做括号转换或去"(等专业)"等语义裁剪——写入值必须精确等于 t_major.major_name，
     * 否则查组的数组交集匹配永远命中不了且无法定位原因。名字形态由本地 AI 提取阶段负责对齐。
     * 幻觉名一律丢弃并告警，绝不写入库。
     * </p>
     *
     * @return 合法名列表（库中原名，已去重，顺序保留）；空表示无有效值
     */
    private List<String> resolveSecondaryMajors(String raw, Set<String> validMajorNames, int rowNum) {
        List<String> tokens = parseList(raw);
        if (tokens.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> resolved = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String token : tokens) {
            String name = token.trim();
            if (!StringUtils.hasText(name)) {
                continue;
            }
            if (!validMajorNames.contains(name)) {
                log.warn("第{}行: 二级专业[{}]不在专业库中，已丢弃", rowNum, name);
                continue;
            }
            if (seen.add(name)) {
                resolved.add(name);
            }
        }
        return resolved;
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

    private record ExistingMajorYear(Integer majorId, boolean hasEnrollmentCount) {}

    /** 与写入 SQL 一致：已有同年多条时，只看数组中的第一条。 */
    private Map<String, ExistingMajorYear> indexExistingMajorYears(Integer groupId) {
        List<AdmissionMajorScore> existingMajors = admissionMajorScoreMapper.selectList(
                Wrappers.lambdaQuery(AdmissionMajorScore.class)
                        .eq(AdmissionMajorScore::getGroupId, groupId)
                        .eq(AdmissionMajorScore::getIsDeleted, false)
                        .select(AdmissionMajorScore::getId, AdmissionMajorScore::getMajorCode,
                                AdmissionMajorScore::getHistory));
        Map<String, ExistingMajorYear> years = new HashMap<>();
        ObjectMapper om = new ObjectMapper();
        for (AdmissionMajorScore major : existingMajors) {
            if (!(major.getHistory() instanceof List<?> entries)) {
                continue;
            }
            for (Object item : entries) {
                try {
                    Map<?, ?> entry = item instanceof Map<?, ?> map ? map : om.convertValue(item, Map.class);
                    Object rawYear = entry == null ? null : entry.get("year");
                    if (rawYear != null) {
                        int year = Integer.parseInt(rawYear.toString().strip());
                        years.putIfAbsent(major.getMajorCode() + "_" + year,
                                new ExistingMajorYear(major.getId(), entry.get("enrollmentCount") != null));
                    }
                } catch (IllegalArgumentException e) {
                    log.warn("解析 history 年份失败，跳过该条: {}", e.getMessage());
                }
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

    /** DB 默认「不限」表示未设置选科约束，补空判定时与 null/空串等同。 */
    private boolean isBlankRequirementType(String requirementType) {
        return requirementType == null || requirementType.isBlank() || "不限".equals(requirementType.trim());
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

    /** 导入时的专业组业务键（校验阶段与写库阶段必须同一口径）。 */
    private static String buildGroupKey(String universityName, String province, String batch,
                                        String subjectType, String groupCode) {
        return String.join("_", universityName, province, batch, subjectType, groupCode);
    }

    /** 统一年份下某省的改革模式，按省缓存避免逐行查字典。 */
    private String targetReformModel(ImportValidationContext ctx, String province) {
        return ctx.targetReformModels.computeIfAbsent(province,
                p -> provinceReformService.getReformModel(p, ctx.configSnapshot.unifiedYear()));
    }

    /** 某导入行归一后的专业组科类（DTO 本身保持 Excel 原始值）。 */
    private static String groupSubjectType(ImportValidationContext ctx, AdmissionImportDTO row) {
        String normalized = ctx.groupSubjectTypeByRow.get(row);
        return StringUtils.hasText(normalized) ? normalized : row.getSubjectType().trim();
    }

    private static boolean isTraditionalReformModel(String reformModel) {
        return !ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(reformModel)
                && !ReformModelEnum.THREE_PLUS_THREE.getValue().equals(reformModel);
    }

    /** 旧高考遗留在明细上的单值「文科」/「理科」标记，不是真正的选科要求。 */
    private static boolean isLegacyCategoryMarker(List<String> subjects) {
        if (subjects == null || subjects.size() != 1) {
            return false;
        }
        String subject = subjects.get(0);
        if (subject == null) {
            return false;
        }
        String trimmed = subject.trim();
        return SubjectCategoryUtil.ARTS.equals(trimmed) || SubjectCategoryUtil.SCIENCE.equals(trimmed);
    }

    /** 非传统文理目标下，把旧文理科标记归一到「不限」，避免 C 端选科匹配继续按旧科类拦截。 */
    private AdmissionSubjectRequirementValidator.Validated normalizeSelectionRequirement(
            ImportValidationContext ctx,
            AdmissionImportDTO row,
            AdmissionSubjectRequirementValidator.Validated requirement) {
        if (isTraditionalReformModel(targetReformModel(ctx, row.getProvince().trim()))) {
            return requirement;
        }
        if (isLegacyCategoryMarker(requirement.subjects())) {
            return new AdmissionSubjectRequirementValidator.Validated("不限", List.of());
        }
        return requirement;
    }

    /**
     * 校验科类：必须是合法科类，且符合该省该年份的改革模式
     * （3+1+2：物理类/历史类/不分文理；传统文理：文科/理科/不分文理；3+3：不分文理）。
     *
     * @return trim 后的科类
     */
    private String validateSubjectType(String subjectType, String province, Short year) {
        String trimmed = subjectType == null ? null : subjectType.trim();
        String error = subjectTypeError(trimmed, province, year);
        if (error != null) {
            throw new BusinessException(400, error);
        }
        return trimmed;
    }

    /** 校验招生类型必填且命中启用中的字典值，返回 trim 后的值。 */
    private String validatePlanType(String planType) {
        if (!StringUtils.hasText(planType)) {
            throw new BusinessException(400, "招生类型不能为空");
        }
        String trimmed = planType.trim();
        if (trimmed.length() > 50) {
            throw new BusinessException(400, "招生类型不能超过50个字符");
        }
        Long count = planTypeDictMapper.selectCount(new LambdaQueryWrapper<PlanTypeDict>()
                .eq(PlanTypeDict::getPlanType, trimmed)
                .eq(PlanTypeDict::getIsActive, true));
        if (count == null || count == 0) {
            throw new BusinessException(400, "招生类型[" + trimmed + "]不存在或未启用");
        }
        return trimmed;
    }

    /** 导入文件必须包含“招生类型”列；缺列时直接返回单条明确错误。 */
    private void validateImportHeader(MultipartFile file) {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessException(400, "Excel文件中没有工作表");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(0);
            DataFormatter formatter = new DataFormatter();
            boolean found = false;
            if (header != null) {
                for (int i = 0; i < header.getLastCellNum(); i++) {
                    Cell cell = header.getCell(i);
                    if (cell != null && "招生类型".equals(formatter.formatCellValue(cell).trim())) {
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                throw new BusinessException(400, "缺少招生类型列");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("读取Excel表头失败", e);
            throw new BusinessException(400, "读取Excel文件失败: " + e.getMessage());
        }
    }

    /** 科类校验的错误信息；合法时返回 null（单条新增/修改与 Excel 导入共用同一口径）。 */
    private String subjectTypeError(String subjectType, String province, Short year) {
        if (!StringUtils.hasText(subjectType)) {
            return "科类不能为空";
        }
        if (!SubjectCategoryUtil.ALL.contains(subjectType)) {
            return "科类[" + subjectType + "]不合法，只允许：物理类/历史类/文科/理科/不分文理";
        }
        String reformModel = provinceReformService.getReformModel(province, year);
        Set<String> allowed = SubjectCategoryUtil.allowedFor(reformModel);
        if (!allowed.contains(subjectType)) {
            return "科类[" + subjectType + "]与" + province + year + "年改革模式[" + reformModel
                    + "]不符，只允许：" + String.join("/", new TreeSet<>(allowed));
        }
        return null;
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
        vo.setSubjectType(entity.getSubjectType());
        vo.setEnrollmentCode(entity.getEnrollmentCode());
        vo.setGroupCode(entity.getGroupCode());
        vo.setGroupName(entity.getGroupName());
        vo.setPlanType(entity.getPlanType());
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
        vo.setSubjectType(entity.getSubjectType());
        vo.setEnrollmentCode(entity.getEnrollmentCode());
        vo.setGroupCode(entity.getGroupCode());
        vo.setGroupName(entity.getGroupName());
        vo.setPlanType(entity.getPlanType());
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
