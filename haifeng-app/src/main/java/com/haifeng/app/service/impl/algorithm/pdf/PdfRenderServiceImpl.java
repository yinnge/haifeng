package com.haifeng.app.service.impl.algorithm.pdf;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.service.algorithm.pdf.PdfRenderService;
import com.haifeng.app.service.algorithm.wish.WishPlanService;
import com.haifeng.app.util.algorithm.pdf.EnrichmentLoader;
import com.haifeng.app.vo.algorithm.pdf.CityEnrichmentVO;
import com.haifeng.app.vo.algorithm.pdf.MacroAnalysisVO;
import com.haifeng.app.vo.algorithm.pdf.MapResultItem;
import com.haifeng.app.vo.algorithm.pdf.MajorEnrichmentVO;
import com.haifeng.app.vo.algorithm.pdf.PdfRenderData;
import com.haifeng.app.vo.algorithm.pdf.PlanSnapshot;
import com.haifeng.app.vo.algorithm.pdf.ReduceResult;
import com.haifeng.app.vo.algorithm.wish.WishPlanLimitVO;
import com.haifeng.common.entity.algorithm.pdf.PdfReport;
import com.haifeng.common.entity.algorithm.wish.WishGroupSnapshot;
import com.haifeng.common.entity.algorithm.wish.WishMajorSnapshot;
import com.haifeng.common.enums.PdfReportStatus;
import com.haifeng.common.enums.ProvinceExamSiteEnum;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.pdf.PdfReportMapper;
import com.haifeng.common.mapper.algorithm.wish.WishGroupSnapshotMapper;
import com.haifeng.common.mapper.algorithm.wish.WishMajorSnapshotMapper;
import com.haifeng.common.response.ResultCode;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.vladsch.flexmark.ext.tables.TablesExtension;
import com.vladsch.flexmark.html.HtmlRenderer;
import com.vladsch.flexmark.parser.Parser;
import com.vladsch.flexmark.util.ast.Node;
import lombok.extern.slf4j.Slf4j;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PdfRenderServiceImpl implements PdfRenderService {

    private static final String LOGO_URL =
            "https://img.imgos.cn/cdn/21/20260513/852338961e39f515618e03596c4b2e71.png";
    private static final String FONT_FAMILY = "Noto Sans SC";

    private final PdfReportMapper pdfReportMapper;
    private final WishGroupSnapshotMapper wishGroupSnapshotMapper;
    private final WishMajorSnapshotMapper wishMajorSnapshotMapper;
    private final ObjectMapper objectMapper;
    private final EnrichmentLoader enrichmentLoader;
    private final WishPlanService wishPlanService;

    private final Parser flexmarkParser;
    private final HtmlRenderer flexmarkRenderer;
    private final TemplateEngine templateEngine;

    private volatile String cachedLogoDataUri;

    private record CachedPdf(byte[] data, OffsetDateTime updatedAt) {}
    private final ConcurrentHashMap<Integer, CachedPdf> pdfCache = new ConcurrentHashMap<>();

    public PdfRenderServiceImpl(PdfReportMapper pdfReportMapper,
                                 WishGroupSnapshotMapper wishGroupSnapshotMapper,
                                 WishMajorSnapshotMapper wishMajorSnapshotMapper,
                                 ObjectMapper objectMapper,
                                 EnrichmentLoader enrichmentLoader,
                                 WishPlanService wishPlanService) {
        this.pdfReportMapper = pdfReportMapper;
        this.wishGroupSnapshotMapper = wishGroupSnapshotMapper;
        this.wishMajorSnapshotMapper = wishMajorSnapshotMapper;
        this.objectMapper = objectMapper;
        this.enrichmentLoader = enrichmentLoader;
        this.wishPlanService = wishPlanService;

        this.flexmarkParser = Parser.builder()
                .extensions(java.util.Collections.singletonList(TablesExtension.create()))
                .build();
        this.flexmarkRenderer = HtmlRenderer.builder()
                .extensions(java.util.Collections.singletonList(TablesExtension.create()))
                .build();

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(true);
        this.templateEngine = new TemplateEngine();
        // SpEL 方言：支持 Groovy 风格安全导航 ?. 等模板中已有语法（OGNL 不支持）
        this.templateEngine.setDialect(new org.thymeleaf.spring6.dialect.SpringStandardDialect());
        this.templateEngine.setTemplateResolver(resolver);
    }

    @Override
    public byte[] renderPdf(Long userId, Integer recordId) {
        log.info("Rendering PDF, userId={}, recordId={}", userId, recordId);

        PdfReport report = pdfReportMapper.selectById(recordId);
        if (report == null || !userId.equals(report.getMemberId())
                || Boolean.TRUE.equals(report.getDeleted())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "报告记录不存在");
        }
        if (report.getStatus() != PdfReportStatus.SUCCESS) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "报告尚未生成完成");
        }

        CachedPdf cached = pdfCache.get(recordId);
        if (cached != null && cached.updatedAt().equals(report.getUpdatedAt())) {
            log.debug("PDF cache hit, recordId={}", recordId);
            return cached.data();
        }

        return doRender(report);
    }

    @Override
    public byte[] renderPdf(Integer recordId) {
        log.info("Rendering PDF (no auth), recordId={}", recordId);

        PdfReport report = pdfReportMapper.selectById(recordId);
        if (report == null || Boolean.TRUE.equals(report.getDeleted())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "报告记录不存在");
        }
        if (report.getStatus() != PdfReportStatus.SUCCESS) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "报告尚未生成完成");
        }

        CachedPdf cached = pdfCache.get(recordId);
        if (cached != null && cached.updatedAt().equals(report.getUpdatedAt())) {
            log.debug("PDF cache hit, recordId={}", recordId);
            return cached.data();
        }

        return doRender(report);
    }

    private byte[] doRender(PdfReport report) {
        Integer recordId = report.getId();
        PlanSnapshot planSnapshot = parseJson(report.getPlanSnapshot(), PlanSnapshot.class);
        List<MapResultItem> mapResults = parseJsonList(report.getMapResults(), MapResultItem.class);
        ReduceResult reduceResult = parseJson(report.getReduceResult(), ReduceResult.class);

        // 3. 加载快照数据
        Integer planId = report.getPlanId();
        List<WishGroupSnapshot> groupSnapshots = wishGroupSnapshotMapper.selectList(
                new LambdaQueryWrapper<WishGroupSnapshot>()
                        .eq(WishGroupSnapshot::getPlanId, planId)
                        .orderByAsc(WishGroupSnapshot::getGroupSortOrder));

        // 3.1 批量加载所有专业快照（避免按组逐次查询）
        List<Integer> groupSnapshotIds = groupSnapshots.stream()
                .map(WishGroupSnapshot::getId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
        Map<Integer, List<WishMajorSnapshot>> majorsByGroup = new HashMap<>();
        if (!groupSnapshotIds.isEmpty()) {
            List<WishMajorSnapshot> allMajors = wishMajorSnapshotMapper.selectList(
                    new LambdaQueryWrapper<WishMajorSnapshot>()
                            .in(WishMajorSnapshot::getGroupSnapshotId, groupSnapshotIds)
                            .eq(WishMajorSnapshot::getIsExported, true)
                            .orderByAsc(WishMajorSnapshot::getMajorSortOrder));
            for (WishMajorSnapshot m : allMajors) {
                majorsByGroup.computeIfAbsent(m.getGroupSnapshotId(), k -> new ArrayList<>()).add(m);
            }
        }

        // 3.2 批量加载所有专业增强数据（避免 N+1 查询）
        List<Long> allMajorIds = majorsByGroup.values().stream()
                .flatMap(List::stream)
                .map(WishMajorSnapshot::getMajorId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, MajorEnrichmentVO> majorEnrichmentMap = enrichmentLoader.loadMajorsBatch(allMajorIds);

        // 4. 组装渲染数据
        List<PdfRenderData.GroupRenderData> groupRenderList = new ArrayList<>();
        List<PdfRenderData.SummaryRow> summaryRows = new ArrayList<>();
        Map<String, CityEnrichmentVO> cityEnrichmentCache = new HashMap<>();

        for (WishGroupSnapshot gs : groupSnapshots) {
            // 匹配 AI 结果
            MapResultItem aiResult = mapResults.stream()
                    .filter(m -> gs.getId().equals(m.getGroupSnapshotId()))
                    .findFirst()
                    .orElse(null);

            // 从批量加载结果中获取可导出专业
            List<WishMajorSnapshot> majorSnapshots = majorsByGroup.getOrDefault(gs.getId(), Collections.emptyList());

            if (majorSnapshots.isEmpty()) {
                continue;
            }

            // 加载城市增强数据（同城缓存）
            CityEnrichmentVO cityEnrichment = gs.getCityName() != null
                    ? cityEnrichmentCache.computeIfAbsent(gs.getCityName(), enrichmentLoader::loadCity)
                    : null;

            List<PdfRenderData.MajorRenderData> majorRenderList = majorSnapshots.stream()
                    .map(m -> {
                        // 历史录取分
                        List<PdfRenderData.HistoryScoreRender> historyRenders = m.getHistoryScores() != null
                                ? m.getHistoryScores().stream()
                                        .map(h -> PdfRenderData.HistoryScoreRender.builder()
                                                .year(h.getYear())
                                                .minScore(h.getMinScore())
                                                .minRank(h.getMinRank())
                                                .avgScore(h.getAvgScore())
                                                .avgRank(h.getAvgRank())
                                                .maxScore(h.getMaxScore())
                                                .maxRank(h.getMaxRank())
                                                .admissionCount(h.getAdmissionCount())
                                                .build())
                                        .collect(Collectors.toList())
                                : null;

                        // 汇总表行（包含历史分数）
                        summaryRows.add(PdfRenderData.SummaryRow.builder()
                                .universityName(gs.getUniversityName())
                                .groupName(gs.getGroupName())
                                .groupCode(gs.getGroupCode())
                                .planType(gs.getPlanType())
                                .majorName(m.getMajorName())
                                .majorCode(m.getMajorCode())
                                .levelShort(m.getLevelShort())
                                .safetyLevel(m.getSafetyLevel())
                                .tuition(m.getTuition())
                                .cityName(gs.getCityName())
                                .historyScores(historyRenders)
                                .build());

                        // 从批量加载结果中获取专业增强数据
                        MajorEnrichmentVO majorEnrichment = m.getMajorId() != null
                                ? majorEnrichmentMap.get(m.getMajorId()) : null;

                        return PdfRenderData.MajorRenderData.builder()
                                .majorId(m.getMajorId())
                                .majorName(m.getMajorName())
                                .majorCode(m.getMajorCode())
                                .duration(m.getDuration())
                                .tuition(m.getTuition())
                                .admissionCount(m.getAdmissionCount())
                                .safetyLevel(m.getSafetyLevel())
                                .levelShort(m.getLevelShort())
                                .historyScores(historyRenders)
                                .majorEnrichment(majorEnrichment)
                                .build();
                    })
                    .collect(Collectors.toList());

            // AI 评语 Markdown → HTML
            String commentaryHtml = null;
            Boolean aiSuccess = false;
            if (aiResult != null) {
                aiSuccess = aiResult.getSuccess();
                if (aiResult.getCommentary() != null && !aiResult.getCommentary().isBlank()) {
                    commentaryHtml = markdownToHtml(aiResult.getCommentary());
                }
            }

            groupRenderList.add(PdfRenderData.GroupRenderData.builder()
                    .groupSnapshotId(gs.getId())
                    .universityId(gs.getUniversityId())
                    .universityName(gs.getUniversityName())
                    .cityName(gs.getCityName())
                    .groupCode(gs.getGroupCode())
                    .groupName(gs.getGroupName())
                    .planType(gs.getPlanType())
                    .category(gs.getCategory())
                    .nature(gs.getNature())
                    .tags(gs.getTags())
                    .subjects(gs.getSubjects())
                    .groupSortOrder(gs.getGroupSortOrder())
                    .commentaryHtml(commentaryHtml)
                    .aiSuccess(aiSuccess)
                    .cityEnrichment(cityEnrichment)
                    .majors(majorRenderList)
                    .build());
        }

        // 5. Reduce 结果 Markdown → HTML
        String studentProfileHtml = "";
        String universityAnalysisHtml = "";
        String majorAnalysisHtml = "";
        String cityAnalysisHtml = "";
        String rankingTableHtml = "";
        String reasoningHtml = "";
        String chartBase64 = null;
        String swotHtml = "";
        String recommendationHtml = "";
        String trackAnalysisHtml = "";
        String policyAnalysisHtml = "";
        List<PdfRenderData.HtmlPartResult> sixthPartResults = new ArrayList<>();
        List<PdfRenderData.HtmlPartResult> seventhPartResults = new ArrayList<>();
        List<PdfRenderData.HtmlPartResult> eighthPartResults = new ArrayList<>();
        PdfRenderData.HtmlPartResult ninthPartResult = null;
        String soeDirectionHtml = "";
        String civilServiceHtml = "";
        String civilServiceChartBase64 = null;
        List<PdfRenderData.HtmlPartResult> privateSectorResults = new ArrayList<>();

        if (reduceResult != null) {
            // 第一部分：学生画像
            if (reduceResult.getStudentProfile() != null && !reduceResult.getStudentProfile().isBlank()) {
                studentProfileHtml = markdownToHtml(reduceResult.getStudentProfile());
            }

            // 第二部分：外部宏观全景研判
            MacroAnalysisVO macroAnalysis = reduceResult.getMacroAnalysis();
            if (macroAnalysis != null) {
                // 院校分析
                if (macroAnalysis.getUniversityAnalysis() != null) {
                    StringBuilder uniSb = new StringBuilder();
                    for (MacroAnalysisVO.UniversityAnalysis ua : macroAnalysis.getUniversityAnalysis()) {
                        uniSb.append("### ").append(ua.getUniversityName()).append("\n");
                        if (ua.getTags() != null && !ua.getTags().isEmpty()) {
                            uniSb.append("**标签**：").append(String.join("、", ua.getTags())).append("\n\n");
                        }
                        if (ua.getCategory() != null) uniSb.append("**类别**：").append(ua.getCategory()).append("\n\n");
                        if (ua.getNature() != null) uniSb.append("**办学性质**：").append(ua.getNature()).append("\n\n");
                        if (ua.getAiAnalysis() != null) uniSb.append(ua.getAiAnalysis()).append("\n\n");
                    }
                    universityAnalysisHtml = markdownToHtml(uniSb.toString());
                }

                // 专业分析
                if (macroAnalysis.getMajorAnalysis() != null) {
                    StringBuilder majSb = new StringBuilder();
                    for (MacroAnalysisVO.MajorAnalysis ma : macroAnalysis.getMajorAnalysis()) {
                        majSb.append("### ").append(ma.getMajorName()).append("\n");
                        majSb.append("**学科门类**：").append(ma.getMajorCategory() != null ? ma.getMajorCategory() : "未知").append("\n\n");
                        majSb.append("**专业类**：").append(ma.getParentCategory() != null ? ma.getParentCategory() : "未知").append("\n\n");
                        majSb.append("**授予学位**：").append(ma.getDegreeAwarded() != null ? ma.getDegreeAwarded() : "未知").append("\n\n");
                        if (ma.getEmploymentRate() != null) majSb.append("**就业率**：").append(ma.getEmploymentRate()).append("%\n\n");
                        if (ma.getSalaryMin() != null || ma.getSalaryMax() != null) {
                            majSb.append("**薪资范围**：");
                            majSb.append(ma.getSalaryMin() != null ? ma.getSalaryMin() : "?");
                            majSb.append(" - ");
                            majSb.append(ma.getSalaryMax() != null ? ma.getSalaryMax() : "?");
                            majSb.append(" 元/月\n\n");
                        }
                        if (ma.getAiAnalysis() != null) majSb.append(ma.getAiAnalysis()).append("\n\n");
                    }
                    majorAnalysisHtml = markdownToHtml(majSb.toString());
                }

                // 城市分析
                if (macroAnalysis.getCityAnalysis() != null) {
                    StringBuilder citySb = new StringBuilder();
                    for (MacroAnalysisVO.CityAnalysis ca : macroAnalysis.getCityAnalysis()) {
                        citySb.append("### ").append(ca.getCityName()).append("\n");
                        if (ca.getCityLevel() != null) citySb.append("**城市等级**：").append(ca.getCityLevel()).append("\n\n");
                        if (ca.getGdp() != null) citySb.append("**GDP**：").append(ca.getGdp()).append(" 亿元\n\n");
                        if (ca.getGdpGrowthRate() != null) citySb.append("**GDP增长率**：").append(ca.getGdpGrowthRate()).append("%\n\n");
                        if (ca.getFortune500Count() != null) citySb.append("**世界500强数量**：").append(ca.getFortune500Count()).append("\n\n");
                        if (ca.getMainIndustries() != null && !ca.getMainIndustries().isEmpty()) {
                            citySb.append("**主要产业**：").append(String.join("、", ca.getMainIndustries())).append("\n\n");
                        }
                        if (ca.getEmergingIndustries() != null && !ca.getEmergingIndustries().isEmpty()) {
                            citySb.append("**新兴产业**：").append(String.join("、", ca.getEmergingIndustries())).append("\n\n");
                        }
                        if (ca.getAvgSalary() != null) citySb.append("**平均薪资**：").append(ca.getAvgSalary()).append(" 元/月\n\n");
                        if (ca.getUnemploymentRate() != null) citySb.append("**失业率**：").append(ca.getUnemploymentRate()).append("%\n\n");
                        if (ca.getAiAnalysis() != null) citySb.append(ca.getAiAnalysis()).append("\n\n");
                    }
                    cityAnalysisHtml = markdownToHtml(citySb.toString());
                }

                // 综合考虑
                MacroAnalysisVO.ComprehensiveAnalysis comprehensive = macroAnalysis.getComprehensiveAnalysis();
                if (comprehensive != null) {
                    // 排名表
                    if (comprehensive.getRanking() != null && !comprehensive.getRanking().isEmpty()) {
                        StringBuilder rankSb = new StringBuilder();
                        rankSb.append("| 排名 | 专业组 | 大学 | 城市 | 专业 | 综合得分 | 档位 |\n");
                        rankSb.append("|------|--------|------|------|------|----------|------|\n");
                        for (MacroAnalysisVO.RankingItem item : comprehensive.getRanking()) {
                            rankSb.append("| ").append(item.getRank())
                                    .append(" | ").append(item.getGroupName())
                                    .append(" | ").append(item.getUniversityName())
                                    .append(" | ").append(item.getCityName())
                                    .append(" | ").append(item.getMajorName())
                                    .append(" | ").append(item.getScore())
                                    .append(" | ").append(item.getLevelShort())
                                    .append(" |\n");
                        }
                        rankingTableHtml = markdownToHtml(rankSb.toString());
                    }

                    // 排序理由
                    if (comprehensive.getReasoning() != null && !comprehensive.getReasoning().isBlank()) {
                        reasoningHtml = markdownToHtml(comprehensive.getReasoning());
                    }

                    // 图表
                    chartBase64 = comprehensive.getChartBase64();
                }
            }

            // 第三部分：SWOT 和推荐梯队
            if (reduceResult.getSwot() != null && !reduceResult.getSwot().isBlank()) {
                swotHtml = markdownToHtml(reduceResult.getSwot());
            }
            if (reduceResult.getRecommendation() != null && !reduceResult.getRecommendation().isBlank()) {
                recommendationHtml = markdownToHtml(reduceResult.getRecommendation());
            }

            // 第二部分：赛道分类研判 & 政策红利分析
            MacroAnalysisVO macro = reduceResult.getMacroAnalysis();
            if (macro != null) {
                if (macro.getTrackAnalysis() != null && !macro.getTrackAnalysis().isBlank()) {
                    trackAnalysisHtml = markdownToHtml(macro.getTrackAnalysis());
                }
                if (macro.getPolicyAnalysis() != null && !macro.getPolicyAnalysis().isBlank()) {
                    policyAnalysisHtml = markdownToHtml(macro.getPolicyAnalysis());
                }
            }

            // 第六部分：大学专项拆解
            if (reduceResult.getSixthPartResults() != null) {
                for (ReduceResult.HtmlPartResult part : reduceResult.getSixthPartResults()) {
                    sixthPartResults.add(PdfRenderData.HtmlPartResult.builder()
                            .identifier(part.getIdentifier())
                            .title(part.getTitle())
                            .contentMd(markdownToHtml(part.getContentMd()))
                            .build());
                }
            }

            // 第七部分：专业专项拆解
            if (reduceResult.getSeventhPartResults() != null) {
                for (ReduceResult.HtmlPartResult part : reduceResult.getSeventhPartResults()) {
                    seventhPartResults.add(PdfRenderData.HtmlPartResult.builder()
                            .identifier(part.getIdentifier())
                            .title(part.getTitle())
                            .contentMd(markdownToHtml(part.getContentMd()))
                            .build());
                }
            }

            // 第八部分：城市专项拆解
            if (reduceResult.getEighthPartResults() != null) {
                for (ReduceResult.HtmlPartResult part : reduceResult.getEighthPartResults()) {
                    eighthPartResults.add(PdfRenderData.HtmlPartResult.builder()
                            .identifier(part.getIdentifier())
                            .title(part.getTitle())
                            .contentMd(markdownToHtml(part.getContentMd()))
                            .build());
                }
            }

            // 第九部分：综合评判
            if (reduceResult.getNinthPartResult() != null) {
                ninthPartResult = PdfRenderData.HtmlPartResult.builder()
                        .identifier(reduceResult.getNinthPartResult().getIdentifier())
                        .title(reduceResult.getNinthPartResult().getTitle())
                        .contentMd(markdownToHtml(reduceResult.getNinthPartResult().getContentMd()))
                        .build();
            }

            // 第十部分：就业前景与展望
            if (reduceResult.getSoeDirectionResult() != null
                    && reduceResult.getSoeDirectionResult().getContentMd() != null
                    && !reduceResult.getSoeDirectionResult().getContentMd().isBlank()) {
                soeDirectionHtml = markdownToHtml(reduceResult.getSoeDirectionResult().getContentMd());
            }
            if (reduceResult.getCivilServiceResult() != null
                    && reduceResult.getCivilServiceResult().getContentMd() != null
                    && !reduceResult.getCivilServiceResult().getContentMd().isBlank()) {
                civilServiceHtml = markdownToHtml(reduceResult.getCivilServiceResult().getContentMd());
            }
            civilServiceChartBase64 = reduceResult.getCivilServiceChartBase64();
            if (reduceResult.getPrivateSectorResults() != null) {
                for (ReduceResult.HtmlPartResult part : reduceResult.getPrivateSectorResults()) {
                    privateSectorResults.add(PdfRenderData.HtmlPartResult.builder()
                            .identifier(part.getIdentifier())
                            .title(part.getTitle())
                            .contentMd(markdownToHtml(part.getContentMd()))
                            .build());
                }
            }
        }

        // 6. 构建按档位分组的汇总数据
        WishPlanLimitVO levelLimits = wishPlanService.getDefaultLimits();

        // 11.1 用户省份对应的省级教育考试院
        PdfRenderData.ProvinceExamSiteVO provinceExamSite = null;
        String planProvince = planSnapshot != null ? planSnapshot.getPlanProvince() : null;
        ProvinceExamSiteEnum examSite = ProvinceExamSiteEnum.findByProvince(planProvince);
        if (examSite != null) {
            provinceExamSite = PdfRenderData.ProvinceExamSiteVO.builder()
                    .province(examSite.getProvince())
                    .siteName(examSite.getSiteName())
                    .url(examSite.getUrl())
                    .build();
        }

        // 11.2 志愿表大学去重 -> 批量查官网 -> 过滤未收录
        List<Long> universityIds = groupSnapshots.stream()
                .map(WishGroupSnapshot::getUniversityId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, String> websiteMap = enrichmentLoader.loadUniversityWebsites(universityIds);
        List<PdfRenderData.UniversitySiteVO> universitySites = groupSnapshots.stream()
                .filter(gs -> gs.getUniversityId() != null && gs.getUniversityName() != null)
                .collect(Collectors.toMap(WishGroupSnapshot::getUniversityId, WishGroupSnapshot::getUniversityName, (a, b) -> a, java.util.LinkedHashMap::new))
                .entrySet().stream()
                .filter(e -> websiteMap.containsKey(e.getKey()))
                .map(e -> PdfRenderData.UniversitySiteVO.builder()
                        .universityName(e.getValue())
                        .website(websiteMap.get(e.getKey()))
                        .build())
                .collect(Collectors.toList());

        // 5档配置：{levelShort, levelName, rangeText, color, bgColor}
        String[][] levelConfig = {
            {"搏", "大胆冲刺", "0.00 ~ 0.30", "#FF4D4F", "#FFF1F0"},
            {"冲", "可以冲击", "0.30 ~ 0.50", "#FFA940", "#FFF7E6"},
            {"稳", "较为稳妥", "0.50 ~ 0.70", "#FADB14", "#FFFBE6"},
            {"保", "比较安全", "0.70 ~ 0.85", "#52C41A", "#F6FFED"},
            {"垫", "高度保底", "0.85 ~ 1.00", "#1890FF", "#E6F7FF"},
            // 数据不足：没有安全系数，单独成组展示，避免报告里被静默丢弃
            {"缺", "数据不足", "—", "#BFBFBF", "#FAFAFA"}
        };

        // 按 levelShort 分组
        Map<String, List<PdfRenderData.SummaryRow>> grouped = summaryRows.stream()
                .filter(r -> r.getLevelShort() != null)
                .collect(Collectors.groupingBy(PdfRenderData.SummaryRow::getLevelShort));

        // 构建 levelGroupSummaries
        List<PdfRenderData.LevelGroupSummary> levelGroupSummaries = new ArrayList<>();
        for (String[] config : levelConfig) {
            String levelShort = config[0];
            List<PdfRenderData.SummaryRow> majors = grouped.getOrDefault(levelShort, Collections.emptyList());
            levelGroupSummaries.add(PdfRenderData.LevelGroupSummary.builder()
                    .levelShort(levelShort)
                    .levelName(config[1])
                    .rangeText(config[2])
                    .color(config[3])
                    .bgColor(config[4])
                    .selectedCount(majors.size())
                    .majors(majors)
                    .build());
        }

        // 7. 组装 PdfRenderData
        PdfRenderData data = PdfRenderData.builder()
                .planYear(planSnapshot != null ? planSnapshot.getPlanYear() : null)
                .planProvince(planSnapshot != null ? planSnapshot.getPlanProvince() : null)
                .reformModel(planSnapshot != null ? planSnapshot.getReformModel() : null)
                .userScore(planSnapshot != null ? planSnapshot.getUserScore() : null)
                .userRank(planSnapshot != null ? planSnapshot.getUserRank() : null)
                .planBatch(planSnapshot != null ? planSnapshot.getPlanBatch() : null)
                .memberProfile(planSnapshot != null ? planSnapshot.getMemberProfile() : null)
                .generatedAt(OffsetDateTime.now().format(
                        DateTimeFormatter.ofPattern("yyyy年MM月dd日")))
                .logoDataUri(getLogoDataUri())
                .studentProfileHtml(studentProfileHtml)
                .universityAnalysisHtml(universityAnalysisHtml)
                .majorAnalysisHtml(majorAnalysisHtml)
                .cityAnalysisHtml(cityAnalysisHtml)
                .rankingTableHtml(rankingTableHtml)
                .reasoningHtml(reasoningHtml)
                .chartBase64(chartBase64)
                .swotHtml(swotHtml)
                .recommendationHtml(recommendationHtml)
                .trackAnalysisHtml(trackAnalysisHtml)
                .policyAnalysisHtml(policyAnalysisHtml)
                .sixthPartResults(sixthPartResults)
                .seventhPartResults(seventhPartResults)
                .eighthPartResults(eighthPartResults)
                .ninthPartResult(ninthPartResult)
                .soeDirectionHtml(soeDirectionHtml)
                .civilServiceHtml(civilServiceHtml)
                .civilServiceChartBase64(civilServiceChartBase64)
                .privateSectorResults(privateSectorResults)
                .levelGroupSummaries(levelGroupSummaries)
                .levelLimits(levelLimits)
                .groups(groupRenderList)
                .provinceExamSite(provinceExamSite)
                .universitySites(universitySites)
                .build();

        // 7. Thymeleaf 渲染
        Context context = new Context();
        context.setVariable("data", data);
        String html = templateEngine.process("pdf-report", context);

        // 8. OpenHTMLtoPDF 渲染
        try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            registerFont(builder);
            builder.withHtmlContent(html, null);
            builder.toStream(os);
            builder.run();
            log.info("PDF rendered successfully, recordId={}, size={}bytes", recordId, os.size());
            byte[] pdfBytes = os.toByteArray();
            pdfCache.put(recordId, new CachedPdf(pdfBytes, report.getUpdatedAt()));
            return pdfBytes;
        } catch (Exception e) {
            log.error("PDF rendering failed, recordId={}", recordId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "PDF渲染失败: " + e.getMessage());
        }
    }

    private String markdownToHtml(String markdown) {
        if (markdown == null || markdown.isBlank()) return "";
        String normalized = convertMarkdownInsideHtmlBlocks(markdown);
        Node document = flexmarkParser.parse(normalized);
        return flexmarkRenderer.render(document);
    }

    /**
     * AI 输出的 markdown 偶尔会内嵌 HTML 块（如 SWOT 的 <div class="swot-conclusion">）。
     * flexmark 对 HTML 块内内容按原始 HTML 输出、不解析 markdown 语法，
     * 导致块内 **加粗** 显示为字面星号（用户可见“**博弈辩证结论**”）。
     * 此处把 HTML 块内的 **text** 预转换为 <strong>text</strong>，
     * 并把块内换行转为 <br/>（HTML 块内的换行默认会被折叠成空格，段落无法分行走）。
     */
    private String convertMarkdownInsideHtmlBlocks(String md) {
        if (!md.contains("<div")) {
            return md;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?is)(<div\\b[^>]*>)(.*?)(</div>)")
                .matcher(md);
        StringBuilder sb = new StringBuilder(md.length() + 64);
        while (m.find()) {
            String converted = m.group(2)
                    // 仅处理加粗（双星），单个 * 混在正文（如乘号）不误伤
                    .replaceAll("\\*\\*(.+?)\\*\\*", "<strong>$1</strong>")
                    .replace("\r\n", "\n")
                    .replaceAll("\\n\\s*\\n+", "<br/><br/>")
                    .replace("\n", "<br/>");
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                    m.group(1) + converted + m.group(3)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private void registerFont(PdfRendererBuilder builder) {
        // 优先使用 classpath 字体
        if (getClass().getResource("/fonts/NotoSansSC-Regular.ttf") != null) {
            builder.useFont(() -> getClass().getResourceAsStream("/fonts/NotoSansSC-Regular.ttf"),
                    FONT_FAMILY);
            log.debug("Registered classpath CJK font");
            return;
        }
        // 回退到 Windows 系统字体
        String[] systemFonts = {
                "C:/Windows/Fonts/msyh.ttc",
                "C:/Windows/Fonts/simhei.ttf",
                "C:/Windows/Fonts/simsun.ttc"
        };
        for (String fontPath : systemFonts) {
            if (new File(fontPath).exists()) {
                final String path = fontPath;
                builder.useFont(() -> {
                    try {
                        return new FileInputStream(path);
                    } catch (java.io.FileNotFoundException e) {
                        log.error("Font file not found: {}", path);
                        return null;
                    }
                }, FONT_FAMILY);
                log.debug("Registered system CJK font: {}", fontPath);
                return;
            }
        }
        log.warn("No CJK font found, Chinese characters may not render correctly in PDF");
    }

    private synchronized String getLogoDataUri() {
        if (cachedLogoDataUri != null) return cachedLogoDataUri;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(LOGO_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(5000);
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream os = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = is.read(buffer)) != -1) {
                    os.write(buffer, 0, n);
                }
                byte[] imageBytes = os.toByteArray();
                String base64 = Base64.getEncoder().encodeToString(imageBytes);
                cachedLogoDataUri = "data:image/png;base64," + base64;
                log.info("Logo downloaded and cached");
            }
        } catch (Exception e) {
            log.warn("Failed to download logo: {}", e.getMessage());
            // M2: 失败时不缓存空串，保持 null 以便下次请求可以重试
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return cachedLogoDataUri;
    }

    private <T> T parseJson(String json, Class<T> clazz) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            log.error("Failed to parse JSON to {}: {}", clazz.getSimpleName(), e.getMessage());
            return null;
        }
    }

    private <T> List<T> parseJsonList(String json, Class<T> clazz) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, clazz));
        } catch (Exception e) {
            log.error("Failed to parse JSON list to {}: {}", clazz.getSimpleName(), e.getMessage());
            return Collections.emptyList();
        }
    }

    @Override
    public void evictCache(Integer recordId) {
        pdfCache.remove(recordId);
        log.debug("PDF cache evicted, recordId={}", recordId);
    }
}
