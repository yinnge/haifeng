package com.haifeng.app.service.impl.major;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.haifeng.app.dto.major.MajorListQueryDTO;
import com.haifeng.app.dto.major.MajorOptionQueryDTO;
import com.haifeng.app.dto.major.MajorRankingQueryDTO;
import com.haifeng.app.service.major.MajorService;
import com.haifeng.app.vo.major.CompetitionBriefVO;
import com.haifeng.app.vo.major.MajorBriefVO;
import com.haifeng.app.vo.major.MajorCategoryStatVO;
import com.haifeng.app.vo.major.MajorDetailVO;
import com.haifeng.app.vo.major.MajorListVO;
import com.haifeng.app.vo.major.MajorOptionVO;
import com.haifeng.app.vo.major.PostgradMajorDirectionBriefVO;
import com.haifeng.common.dto.common.BasePageQueryDTO;
import com.haifeng.common.entity.major.Major;
import com.haifeng.common.entity.major.MajorDetail;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.certificate.CompetitionMajorMapper;
import com.haifeng.common.mapper.major.MajorDetailMapper;
import com.haifeng.common.mapper.major.MajorMapper;
import com.haifeng.common.mapper.major.MajorPostgradDirectionMapper;
import com.haifeng.common.response.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MajorServiceImpl implements MajorService {

    private static final short STATUS_PUBLISHED = 1;
    private static final Set<String> CATALOG_TYPES = Set.of("本科", "职业本科");

    /** sortBy 参数 → 数据库列名映射 */
    private static final Map<String, String> SORT_COLUMN_MAP = Map.of(
            "employmentRate", "employment_rate",
            "salaryMin", "salary_min",
            "salaryMax", "salary_max"
    );

    private final MajorMapper majorMapper;
    private final MajorDetailMapper majorDetailMapper;
    private final MajorPostgradDirectionMapper majorPostgradDirectionMapper;
    private final CompetitionMajorMapper competitionMajorMapper;

    @Override
    public IPage<MajorListVO> page(MajorListQueryDTO dto) {
        Page<Major> page = new Page<>(dto.getPage(), dto.getSize());

        // 收藏过滤：传入收藏的专业 ID 集合时，仅返回这些 ID（与原筛选 AND 组合）。
        // 空集合视作「无匹配」直接返回空页，避免 IN () 生成非法 SQL。
        List<Long> favoriteIds = dto.getIds();
        if (favoriteIds != null && favoriteIds.isEmpty()) {
            return new Page<MajorListVO>(dto.getPage(), dto.getSize());
        }

        // 与「授予学位候选值」接口共用同一份筛选条件，避免两处条件漂移
        LambdaQueryWrapper<Major> wrapper = buildQueryWrapper(dto);

        // 动态排序：综合排序=默认(sort_order, created_at)；就业率/薪资水平按对应列(NULLS LAST)；热度=sort_order
        String sortBy = dto.getSortBy();
        boolean isAsc = "asc".equalsIgnoreCase(dto.getSortOrder());
        String direction = isAsc ? "ASC" : "DESC";
        String orderSql;
        if ("employmentRate".equals(sortBy)) {
            orderSql = "ORDER BY employment_rate " + direction + " NULLS LAST, id DESC";
        } else if ("salaryMax".equals(sortBy)) {
            orderSql = "ORDER BY salary_max " + direction + " NULLS LAST, id DESC";
        } else if ("sortOrder".equals(sortBy)) {
            orderSql = "ORDER BY sort_order " + direction + ", id DESC";
        } else {
            orderSql = "ORDER BY sort_order DESC, created_at DESC";
        }
        wrapper.last(orderSql);

        IPage<Major> entityPage = majorMapper.selectPage(page, wrapper);
        return entityPage.convert(this::toListVO);
    }

    @Override
    public List<String> listDegreeAwardedOptions(MajorListQueryDTO dto) {
        // 与 page() 保持一致的「空 ids = 无匹配」语义
        List<Long> favoriteIds = dto.getIds();
        if (favoriteIds != null && favoriteIds.isEmpty()) {
            return List.of();
        }

        // 与 /list 同一份 WHERE 条件，跨全量匹配记录去重（不分页、不带列表的动态排序）
        LambdaQueryWrapper<Major> wrapper = buildQueryWrapper(dto)
                .isNotNull(Major::getDegreeAwarded)
                .ne(Major::getDegreeAwarded, "")
                // V43 曾修复导入产生的字面量 'null'，此处同样排除
                .ne(Major::getDegreeAwarded, "null")
                .groupBy(Major::getDegreeAwarded)
                .select(Major::getDegreeAwarded)
                .orderByAsc(Major::getDegreeAwarded);

        // 不做 trim：返回什么值，用户点选后用 eq 就能原样命中
        return majorMapper.selectObjs(wrapper).stream()
                .filter(value -> value != null)
                .map(String::valueOf)
                .collect(Collectors.toList());
    }

    /**
     * 构造 /list 与 /degree-awarded/options 共用的筛选条件（仅 WHERE，不含分页与动态排序）。
     * 新增筛选字段时只改这里，保证下拉候选值与列表结果始终基于同一结果集。
     * 注意：调用方需先自行处理 ids 为空集合（= 无匹配）的情况，避免 IN () 生成非法 SQL。
     */
    private LambdaQueryWrapper<Major> buildQueryWrapper(MajorListQueryDTO dto) {
        List<Long> favoriteIds = dto.getIds();
        LambdaQueryWrapper<Major> wrapper = new LambdaQueryWrapper<Major>()
                .eq(Major::getStatus, STATUS_PUBLISHED)
                .like(dto.getName() != null && !dto.getName().isBlank(),
                        Major::getMajorName, dto.getName())
                .like(dto.getCode() != null && !dto.getCode().isBlank(),
                        Major::getMajorCode, dto.getCode())
                .eq(dto.getMajorType() != null && !dto.getMajorType().isBlank(),
                        Major::getMajorType, dto.getMajorType())
                .eq(dto.getMajorCategory() != null && !dto.getMajorCategory().isBlank(),
                        Major::getMajorCategory, dto.getMajorCategory())
                // 授予学位精准匹配，与其它条件 AND；不做 trim，与候选值接口口径一致
                .eq(dto.getDegreeAwarded() != null && !dto.getDegreeAwarded().isBlank(),
                        Major::getDegreeAwarded, dto.getDegreeAwarded())
                .in(favoriteIds != null, Major::getId, favoriteIds);

        // 就业率区间筛选
        if (dto.getEmploymentRateMin() != null) {
            wrapper.ge(Major::getEmploymentRate, dto.getEmploymentRateMin());
        }
        if (dto.getEmploymentRateMax() != null) {
            wrapper.le(Major::getEmploymentRate, dto.getEmploymentRateMax());
        }
        // 月薪区间筛选
        if (dto.getSalaryMin() != null) {
            wrapper.ge(Major::getSalaryMin, dto.getSalaryMin());
        }
        if (dto.getSalaryMax() != null) {
            wrapper.le(Major::getSalaryMax, dto.getSalaryMax());
        }
        return wrapper;
    }

    @Override
    public MajorDetailVO detail(Long majorId) {
        // 1. 查主表
        Major major = majorMapper.selectOne(
                new LambdaQueryWrapper<Major>()
                        .eq(Major::getId, majorId)
                        .eq(Major::getStatus, STATUS_PUBLISHED));
        if (major == null) {
            log.debug("专业不存在或已下架, majorId={}", majorId);
            throw new BusinessException(ResultCode.NOT_FOUND, "专业不存在");
        }

        // 2. 查详情表
        MajorDetail detail = majorDetailMapper.selectByMajorId(majorId);
        if (detail == null) {
            log.debug("专业详情不存在, majorId={}", majorId);
            throw new BusinessException(ResultCode.NOT_FOUND, "专业详情不存在");
        }

        // 3. 合并返回
        return MajorDetailVO.builder()
                // t_major
                .majorName(major.getMajorName())
                .majorCode(major.getMajorCode())
                .majorType(major.getMajorType())
                .disciplineName(major.getDisciplineName())
                .majorCategory(major.getMajorCategory())
                .parentCategory(major.getParentCategory())
                .majorTags(major.getMajorTags())
                .degreeAwarded(major.getDegreeAwarded())
                .employmentRate(major.getEmploymentRate())
                .salaryMin(major.getSalaryMin())
                .salaryMax(major.getSalaryMax())
                .description(major.getDescription())
                // t_major_detail
                .courseCount(detail.getCourseCount())
                .graduateScale(detail.getGraduateScale())
                .maleRatio(detail.getMaleRatio())
                .femaleRatio(detail.getFemaleRatio())
                .majorDescription(detail.getMajorDescription())
                .trainingObjective(detail.getTrainingObjective())
                .trainingRequirement(detail.getTrainingRequirement())
                .subjectRequirement(detail.getSubjectRequirement())
                .careerProspect(detail.getCareerProspect())
                .mainCourses(detail.getMainCourses())
                .knowledgeSkills(detail.getKnowledgeSkills())
                .build();
    }

    @Override
    public List<MajorCategoryStatVO> categoryStats(String majorType) {
        List<Map<String, Object>> rows;
        if (majorType == null) {
            rows = majorMapper.countByCategory();
        } else {
            requireCatalogType(majorType);
            rows = majorMapper.countByCategoryAndType(majorType);
        }
        return rows.stream()
                .map(row -> MajorCategoryStatVO.builder()
                        .majorCategory(String.valueOf(row.get("majorCategory")))
                        .count(((Number) row.get("count")).intValue())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    public List<MajorOptionVO> listOptions(MajorOptionQueryDTO dto) {
        requireCatalogType(dto.getMajorType());
        String category = dto.getMajorCategory();
        String keyword = dto.getKeyword() == null ? "" : dto.getKeyword().strip();
        boolean hasCategory = category != null && !category.isBlank();
        if (!hasCategory && keyword.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "专业类别和名称关键词至少提供一个");
        }

        LambdaQueryWrapper<Major> wrapper = new LambdaQueryWrapper<Major>()
                .select(Major::getId, Major::getMajorName, Major::getMajorCategory)
                .eq(Major::getStatus, STATUS_PUBLISHED)
                .eq(Major::getMajorType, dto.getMajorType())
                // 类别精确匹配，保留分类统计原样返回的值。
                .eq(hasCategory, Major::getMajorCategory, category)
                // 按字面子串匹配，避免将 % 和 _ 当成通配符。
                .apply(!keyword.isEmpty(), "strpos(major_name, {0}) > 0", keyword)
                .orderByAsc(Major::getMajorName)
                .orderByAsc(Major::getId);
        return majorMapper.selectList(wrapper).stream()
                .map(major -> new MajorOptionVO(major.getId(), major.getMajorName(), major.getMajorCategory()))
                .toList();
    }

    private static void requireCatalogType(String majorType) {
        if (majorType == null || !CATALOG_TYPES.contains(majorType)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "专业类型仅支持本科或职业本科");
        }
    }

    @Override
    public IPage<MajorListVO> ranking(MajorRankingQueryDTO dto) {
        Page<Major> page = new Page<>(dto.getPage(), dto.getSize());

        String sortBy = dto.getSortBy();
        String column = SORT_COLUMN_MAP.get(sortBy != null ? sortBy : "employmentRate");
        if (column == null) {
            column = "employment_rate";
        }
        boolean isAsc = "asc".equalsIgnoreCase(dto.getSortOrder());
        String direction = isAsc ? "ASC" : "DESC";

        LambdaQueryWrapper<Major> wrapper = new LambdaQueryWrapper<Major>()
                .eq(Major::getStatus, STATUS_PUBLISHED)
                .like(dto.getName() != null && !dto.getName().isBlank(),
                        Major::getMajorName, dto.getName())
                .eq(dto.getMajorCategory() != null && !dto.getMajorCategory().isBlank(),
                        Major::getMajorCategory, dto.getMajorCategory())
                .last("ORDER BY " + column + " " + direction + " NULLS LAST, id DESC");

        IPage<Major> entityPage = majorMapper.selectPage(page, wrapper);
        return entityPage.convert(this::toListVO);
    }

    @Override
    public IPage<PostgradMajorDirectionBriefVO> postgradDirections(Long majorId, BasePageQueryDTO dto) {
        Major major = majorMapper.selectOne(
                new LambdaQueryWrapper<Major>()
                        .eq(Major::getId, majorId)
                        .eq(Major::getStatus, STATUS_PUBLISHED));
        if (major == null) {
            log.warn("专业不存在或已下架，返回空分页, majorId={}", majorId);
            return new Page<>(dto.getPage(), dto.getSize());
        }
        Page<Map<String, Object>> page = new Page<>(dto.getPage(), dto.getSize());
        IPage<Map<String, Object>> mapPage =
                majorPostgradDirectionMapper.selectPostgradMajorsByMajorId(page, majorId);
        return mapPage.convert(row -> PostgradMajorDirectionBriefVO.builder()
                .id(row.get("id") != null ? ((Number) row.get("id")).longValue() : null)
                .postgradMajorName(row.get("postgradMajorName") != null
                        ? String.valueOf(row.get("postgradMajorName")) : null)
                .category(row.get("category") != null
                        ? String.valueOf(row.get("category")) : null)
                .build());
    }

    @Override
    public IPage<CompetitionBriefVO> competitions(Long majorId, BasePageQueryDTO dto) {
        // 1. 校验专业存在且上架
        Major major = majorMapper.selectOne(
                new LambdaQueryWrapper<Major>()
                        .eq(Major::getId, majorId)
                        .eq(Major::getStatus, STATUS_PUBLISHED));
        if (major == null) {
            log.debug("专业不存在或已下架, majorId={}", majorId);
            throw new BusinessException(ResultCode.NOT_FOUND, "专业不存在");
        }
        // 2. 联表分页
        Page<Map<String, Object>> page = new Page<>(dto.getPage(), dto.getSize());
        IPage<Map<String, Object>> mapPage =
                competitionMajorMapper.selectCompetitionsByMajorId(page, majorId);
        return mapPage.convert(row -> CompetitionBriefVO.builder()
                .competitionId(row.get("competitionId") != null
                        ? ((Number) row.get("competitionId")).longValue() : null)
                .competitionName(row.get("competitionName") != null
                        ? String.valueOf(row.get("competitionName")) : null)
                .build());
    }

    @Override
    public MajorBriefVO getBriefByName(String majorName) {
        Major major = majorMapper.findByMajorName(majorName);
        if (major == null) {
            log.debug("专业不存在或已下架, majorName={}", majorName);
            throw new BusinessException(ResultCode.NOT_FOUND, "专业不存在");
        }
        return MajorBriefVO.builder()
                .id(major.getId())
                .majorCode(major.getMajorCode())
                .majorName(major.getMajorName())
                .disciplineName(major.getDisciplineName())
                .majorType(major.getMajorType())
                .majorCategory(major.getMajorCategory())
                .parentCategory(major.getParentCategory())
                .majorTags(major.getMajorTags())
                .degreeAwarded(major.getDegreeAwarded())
                .studyDuration(major.getStudyDuration())
                .employmentRate(major.getEmploymentRate())
                .salaryMin(major.getSalaryMin())
                .salaryMax(major.getSalaryMax())
                .description(major.getDescription())
                .build();
    }

    private MajorListVO toListVO(Major e) {
        return MajorListVO.builder()
                .id(e.getId())
                .majorCode(e.getMajorCode())
                .majorName(e.getMajorName())
                .majorType(e.getMajorType())
                .disciplineName(e.getDisciplineName())
                .majorCategory(e.getMajorCategory())
                .parentCategory(e.getParentCategory())
                .majorTags(e.getMajorTags())
                .degreeAwarded(e.getDegreeAwarded())
                .studyDuration(e.getStudyDuration())
                .employmentRate(e.getEmploymentRate())
                .salaryMin(e.getSalaryMin())
                .salaryMax(e.getSalaryMax())
                .description(e.getDescription())
                .build();
    }
}
