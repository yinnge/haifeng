package com.haifeng.common.service.algorithm.safety.calculator;

import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.GaokaoConfig;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.algorithm.ProvinceConfig;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.GaokaoConfigCache;
import com.haifeng.common.service.algorithm.safety.BatchLineResolver;
import com.haifeng.common.service.algorithm.safety.dto.BaseScoreResult;
import com.haifeng.common.util.SubjectCategoryUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基础分计算器（线差 + 位次 → 0.01~0.99）。
 *
 * <p>缺失数据兜底：</p>
 * <ol>
 *   <li>证据按<i>年份衰减权重</i>计权，而不是按历史记录条数计权；</li>
 *   <li>线差 / 位次各自按覆盖率缩放后再归一化；</li>
 *   <li>覆盖率低于阈值直接判定"数据不足"，不用 0.5 冒充结论；</li>
 *   <li>中位位次缺失时先取 (最低+最高)/2，都缺才用可配系数（默认 0.95）；</li>
 *   <li>完整度参与数据质量修正，并对收缩幅度设上限，避免 1~2 年历史把结果压平成 0.5；</li>
 *   <li>单年位次相对同组中位数突变超阈值时判为断档（小年），整年证据剔除，不当趋势计入。</li>
 * </ol>
 *
 * <p>线差口径（2026 修正）：历史年份用<i>它自己那一年</i>的批次线，用户侧用档案里的
 * {@code batchDataYear} 对应年份的线；同年缺失时按 [年份-5, 年份] 回退最近年份，
 * 并按距离对权重打折。<b>年份不对外暴露</b>，只影响权重。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScoreBasedCalculator {

    /** 中位位次兜底系数默认值（实测 avgRank/minRank 中位数 ≈ 0.951） */
    private static final double DEFAULT_AVG_RANK_FALLBACK = 0.95;
    /** 证据覆盖率下限默认值 */
    private static final double DEFAULT_MIN_EVIDENCE_COVERAGE = 0.30;
    /** 数据质量完整度下限默认值 */
    private static final double DEFAULT_COMPLETENESS_FLOOR = 0.55;
    /** 数据质量收缩幅度上限默认值（把结果拉向 0.5 的最大比例） */
    private static final double DEFAULT_QUALITY_PULL_CAP = 0.35;
    /** 批次线陈旧衰减系数默认值（每远 1 年） */
    private static final double DEFAULT_LINE_STALENESS_DECAY = 0.85;
    /** 批次线陈旧衰减下限默认值 */
    private static final double DEFAULT_LINE_STALENESS_FLOOR = 0.60;
    /** 位次比率上限 */
    private static final double MAX_RATIO = 3.0;
    /** 断档（小年）判定倍数：某年位次 ≥ 同组有效位次中位数 × 该值即视为断档年，整年证据剔除 */
    private static final double RANK_SPIKE_RATIO = 1.8;
    /** 启动断档检测所需的最少有效位次年份数（少于3年无参照系，不判定） */
    private static final int MIN_YEARS_FOR_SPIKE_DETECTION = 3;
    /** 批次线回退窗口（与 BatchLineResolver 内部保持一致） */
    private static final int LINE_LOOKBACK_YEARS = 5;

    private final ProvinceReformService provinceReformService;
    private final GaokaoConfigCache gaokaoConfigCache;
    private final BatchLineResolver batchLineResolver;

    /**
     * 计算基础分。
     *
     * @param gaokao         用户档案
     * @param historyGroups  历史专业组数据（近5年）
     * @param density        同分密度（可为 null）
     * @param provinceConfig 省份配置（可为 null，使用默认值）
     * @param batch          当前评估专业组的批次（用于匹配批次省控线，可为 null）
     * @return 基础分 + 证据覆盖率；insufficient=true 时调用方不应输出具体等级
     */
    public BaseScoreResult calculate(MemberGaokao gaokao,
                                     List<AdmissionGroup> historyGroups,
                                     BigDecimal density,
                                     ProvinceConfig provinceConfig,
                                     String batch) {
        // 保持原有早退语义：无历史 / 无档案时不应该去读全局配置
        if (historyGroups == null || historyGroups.isEmpty()) {
            return BaseScoreResult.insufficient("无历史录取数据");
        }
        if (gaokao == null || gaokao.getGaokaoYear() == null) {
            return BaseScoreResult.insufficient("用户档案缺少高考年份");
        }
        return calculate(gaokao, historyGroups, density, provinceConfig, batch, gaokaoConfigCache.get());
    }

    /**
     * 计算基础分（批量计算用：全局配置由调用方一次性预取，避免逐条专业查库）。
     *
     * @param config 预取的高考算法全局配置；null 视为配置缺失
     */
    public BaseScoreResult calculate(MemberGaokao gaokao,
                                     List<AdmissionGroup> historyGroups,
                                     BigDecimal density,
                                     ProvinceConfig provinceConfig,
                                     String batch,
                                     GaokaoConfig config) {
        if (historyGroups == null || historyGroups.isEmpty()) {
            return BaseScoreResult.insufficient("无历史录取数据");
        }
        if (gaokao == null || gaokao.getGaokaoYear() == null) {
            return BaseScoreResult.insufficient("用户档案缺少高考年份");
        }

        if (config == null || config.getYearWeights() == null || config.getYearWeights().isEmpty()) {
            log.error("gaokao_config 表无数据或 year_weights 为空，无法计算");
            return BaseScoreResult.insufficient("算法全局配置缺失");
        }

        int yearCount = Math.min(config.getYearWeights().size(), 5);
        double[] yearWeights = new double[yearCount];
        double maxWeightSum = 0;
        for (int i = 0; i < yearCount; i++) {
            yearWeights[i] = config.getYearWeights().get(i).doubleValue();
            maxWeightSum += yearWeights[i];
        }
        if (maxWeightSum <= 0) {
            log.error("gaokao_config.year_weights 全为0，无法计算");
            return BaseScoreResult.insufficient("算法全局配置异常");
        }

        double defaultDensityK = config.getDefaultDensityK().doubleValue();
        double defaultLineSteepness = config.getDefaultLineSteepness().doubleValue();
        double defaultRankSteepness = config.getDefaultRankSteepness().doubleValue();
        double newGaokaoLineWeight = config.getNewGaokaoLineWeight().doubleValue();
        double newGaokaoRankWeight = config.getNewGaokaoRankWeight().doubleValue();
        double oldGaokaoLineWeight = config.getOldGaokaoLineWeight().doubleValue();
        double oldGaokaoRankWeight = config.getOldGaokaoRankWeight().doubleValue();

        double avgRankFallbackFactor = rateOrDefault(config.getAvgRankFallbackFactor(),
                DEFAULT_AVG_RANK_FALLBACK, 0.5, 1.0);
        double minEvidenceCoverage = rateOrDefault(config.getMinEvidenceCoverage(),
                DEFAULT_MIN_EVIDENCE_COVERAGE, 0.0, 1.0);
        double completenessFloor = rateOrDefault(config.getCompletenessFloor(),
                DEFAULT_COMPLETENESS_FLOOR, 0.0, 1.0);
        double qualityPullCap = rateOrDefault(config.getQualityPullCap(),
                DEFAULT_QUALITY_PULL_CAP, 0.0, 1.0);
        double lineDecay = rateOrDefault(config.getLineStalenessDecay(),
                DEFAULT_LINE_STALENESS_DECAY, 0.1, 1.0);
        double lineFloor = rateOrDefault(config.getLineStalenessFloor(),
                DEFAULT_LINE_STALENESS_FLOOR, 0.0, 1.0);

        double densityK = provinceConfig != null && provinceConfig.getDensityK() != null
                ? provinceConfig.getDensityK().doubleValue() : defaultDensityK;
        double lineSteepness = provinceConfig != null && provinceConfig.getLineSteepness() != null
                ? provinceConfig.getLineSteepness().doubleValue() : defaultLineSteepness;
        double rankSteepness = provinceConfig != null && provinceConfig.getRankSteepness() != null
                ? provinceConfig.getRankSteepness().doubleValue() : defaultRankSteepness;

        boolean isNewGaokao = isNewGaokao(gaokao.getGaokaoProvince(), gaokao.getGaokaoYear());
        double lineWeight = isNewGaokao ? newGaokaoLineWeight : oldGaokaoLineWeight;
        double rankWeight = isNewGaokao ? newGaokaoRankWeight : oldGaokaoRankWeight;

        int currentYear = gaokao.getGaokaoYear();
        String province = gaokao.getGaokaoProvince();
        // 批次线表按科类存储（物理类/历史类/文科/理科/不分文理），不能直接用首选科目原值
        String subjectType = SubjectCategoryUtil.resolve(gaokao);

        // ==================== 1. 解析"用户侧"批次线（不暴露年份） ====================
        int userLineYear = resolveUserLineYear(gaokao, currentYear);
        boolean userLineYearKnown = gaokao.getBatchDataYear() != null;
        BatchLineResolver.ResolvedLine resolvedUserLine =
                batchLineResolver.resolve(province, subjectType, batch, userLineYear);
        int userLineScore = resolvedUserLine != null ? resolvedUserLine.scoreLine() : 0;
        int userLineDistance;
        if (resolvedUserLine != null) {
            userLineDistance = resolvedUserLine.distance();
        } else {
            // 回退：档案里存的线（老数据/批次名对不上时的兜底）
            Integer archived = gaokao.getBatchLineScore();
            if (archived != null && archived > 0) {
                userLineScore = archived;
                // 档案未标注线年份时不做陈旧惩罚，避免误伤老数据/游客
                userLineDistance = userLineYearKnown ? Math.max(0, currentYear - userLineYear) : 0;
            } else {
                userLineDistance = -1;
            }
        }

        // 一分一段表与批次线均按「含政策性照顾加分」口径，线差用投档总分计算
        Integer userScore = effectiveTotalScore(gaokao);
        Integer userLineDiff = null;
        if (userScore != null && userLineScore > 0) {
            // 优先现算：库里的 score_above_line 可能因"改了线没重算"而失效
            userLineDiff = userScore - userLineScore;
        } else {
            userLineDiff = gaokao.getScoreAboveLine();
        }
        Integer userRank = gaokao.getRank();

        boolean lineComponentAvailable = userLineDiff != null && userLineScore > 0;
        boolean rankComponentAvailable = userRank != null && userRank > 0;
        if (!lineComponentAvailable && !rankComponentAvailable) {
            return BaseScoreResult.insufficient("用户档案缺少位次与省控线信息");
        }

        // 用户侧"线陈旧"只作用于覆盖率，不改变历史均值
        double userLineStale = userLineDistance > 0
                ? staleFactor(userLineDistance, lineDecay, lineFloor) : 1.0;

        // ==================== 2. 剔除断档年（小年），再按年份累计证据 ====================
        // 断档年的分数与位次同步失真，必须整年剔除（不能只剔位次留线差），
        // 否则历史平均位次被拉大 → rankRatio 虚高 → 算法反而更乐观。
        Set<Short> spikeYears = detectRankSpikeYears(
                historyGroups, currentYear, yearWeights, avgRankFallbackFactor);
        List<AdmissionGroup> effectiveHistory = spikeYears.isEmpty() ? historyGroups
                : historyGroups.stream()
                        .filter(g -> g == null || g.getYear() == null || !spikeYears.contains(g.getYear()))
                        .toList();
        if (!spikeYears.isEmpty()) {
            log.debug("剔除位次断档年: province={}, batch={}, spikeYears={}", province, batch, spikeYears);
        }

        double weightedLineDiff = 0;
        double weightedRank = 0;
        double lineWeightSum = 0;
        double rankWeightSum = 0;
        double expectedFieldWeight = 0;
        double presentFieldWeight = 0;

        List<AdmissionGroup> usableYears = new ArrayList<>();
        for (AdmissionGroup group : effectiveHistory) {
            if (group == null || group.getYear() == null) {
                continue;
            }
            int yearAgo = currentYear - group.getYear();
            if (yearAgo < 1 || yearAgo > yearCount) {
                continue;
            }
            double baseWeight = yearWeights[yearAgo - 1];
            if (baseWeight <= 0) {
                continue;
            }

            // ---- 线差：该历史年用该年的线 ----
            boolean lineUsable = false;
            if (lineComponentAvailable && group.getMinScore() != null) {
                int year = group.getYear();
                // 历史年份可能仍处旧高考：批次线表按当年的文科/理科存储，
                // 而考生当前科类是统一年份口径的物理类/历史类，查询前须按该年改革模式归一。
                String historicalSubjectType = SubjectCategoryUtil.normalizeToReformModel(
                        subjectType,
                        provinceReformService.getReformModel(province, (short) year));
                BatchLineResolver.ResolvedLine resolved =
                        batchLineResolver.resolve(province, historicalSubjectType, batch, year);
                int lineScore;
                int distance;
                if (resolved != null) {
                    lineScore = resolved.scoreLine();
                    distance = resolved.distance();
                } else if (userLineScore > 0) {
                    // 该年整批缺失：退回档案线；档案线年份未知时不做陈旧惩罚
                    lineScore = userLineScore;
                    distance = userLineYearKnown ? Math.abs(year - userLineYear) : 0;
                } else {
                    lineScore = 0;
                    distance = 0;
                }
                if (lineScore > 0) {
                    int histLineDiff = group.getMinScore() - lineScore;
                    if (histLineDiff > 0) {
                        double w = baseWeight * staleFactor(distance, lineDecay, lineFloor);
                        weightedLineDiff += histLineDiff * w;
                        lineWeightSum += w;
                        lineUsable = true;
                    }
                }
            }

            // ---- 位次 ----
            double effRank = resolveEffectiveRank(group, avgRankFallbackFactor);
            boolean rankUsable = effRank > 0;
            if (rankUsable) {
                weightedRank += effRank * baseWeight;
                rankWeightSum += baseWeight;
            }

            if (lineUsable || rankUsable) {
                usableYears.add(group);
                if (lineComponentAvailable) {
                    expectedFieldWeight += baseWeight;
                    if (lineUsable) {
                        presentFieldWeight += baseWeight;
                    }
                }
                if (rankComponentAvailable) {
                    expectedFieldWeight += baseWeight;
                    if (rankUsable) {
                        presentFieldWeight += baseWeight;
                    }
                }
            }
        }

        double coverageLine = lineWeightSum / maxWeightSum * userLineStale;
        double coverageRank = rankWeightSum / maxWeightSum;
        int componentCount = (lineComponentAvailable ? 1 : 0) + (rankComponentAvailable ? 1 : 0);
        double coverage = ((lineComponentAvailable ? coverageLine : 0)
                + (rankComponentAvailable ? coverageRank : 0)) / componentCount;
        double completeness = expectedFieldWeight > 0
                ? presentFieldWeight / expectedFieldWeight : 1.0;

        // ==================== 3. 证据不足直接返回 ====================
        if (lineWeightSum <= 0 && rankWeightSum <= 0) {
            return BaseScoreResult.insufficient("历史数据缺少最低分/最低位次");
        }
        if (coverage < minEvidenceCoverage) {
            return BaseScoreResult.insufficient(String.format(
                    "历史数据覆盖率不足（%.0f%%），暂无法评估录取概率", coverage * 100));
        }

        // ==================== 4. 计算加权平均线差与位次 ====================
        Double lineDiffRatio = null;
        if (lineComponentAvailable && lineWeightSum > 0) {
            double avgHistLine = weightedLineDiff / lineWeightSum;
            if (avgHistLine > 0) {
                lineDiffRatio = Math.min(userLineDiff / avgHistLine, MAX_RATIO);
            }
        }

        Double rankRatio = null;
        if (rankComponentAvailable && rankWeightSum > 0) {
            double avgHistRank = weightedRank / rankWeightSum;
            if (avgHistRank > 0) {
                rankRatio = Math.min(avgHistRank / userRank, MAX_RATIO);
            }
        }

        Double lineScore = lineDiffRatio != null ? asymmetricSigmoid(lineDiffRatio, lineSteepness) : null;
        Double rankScore = rankRatio != null ? asymmetricSigmoid(rankRatio, rankSteepness) : null;

        double effLineWeight = lineWeight * coverageLine;
        double effRankWeight = rankWeight * coverageRank;

        double baseScore;
        if (lineScore != null && rankScore != null) {
            double denom = effLineWeight + effRankWeight;
            baseScore = denom > 0
                    ? (lineScore * effLineWeight + rankScore * effRankWeight) / denom
                    : (lineScore * lineWeight + rankScore * rankWeight) / (lineWeight + rankWeight);
        } else if (lineScore != null) {
            baseScore = lineScore;
        } else if (rankScore != null) {
            baseScore = rankScore;
        } else {
            return BaseScoreResult.insufficient("历史数据无法参与计算");
        }

        // ==================== 5. 风险修正 ====================
        double result = baseScore;

        double volatility = calcVolatility(effectiveHistory, currentYear, userLineScore);
        result = pullToCenter(result, volatility * 0.5);

        Double planRatio = calcPlanRatio(effectiveHistory, currentYear);
        if (planRatio != null) {
            result = applyPlanModifier(result, planRatio);
        }

        if (density != null && density.doubleValue() > 0) {
            double modifier = 1.0 - ((density.doubleValue() - 0.5) * densityK);
            modifier = Math.max(modifier, 0.70);
            result = result * modifier;
        }

        double qualityMod = calcQualityMod(usableYears.size(), volatility, completeness,
                completenessFloor, qualityPullCap);
        result = pullToCenter(result, 1.0 - qualityMod);

        return BaseScoreResult.of(Math.min(Math.max(result, 0.01), 0.99), coverage, completeness);
    }

    /** 投档总分 = 文化总分 + 政策性照顾加分（缺失按 0 处理） */
    private Integer effectiveTotalScore(MemberGaokao gaokao) {
        return gaokao.effectiveTotalScore();
    }

    /**
     * 用户侧批次线的"数据年份"：优先档案里的 batchDataYear，
     * 缺失或越界时回退到高考年份（由解析器再往前找）。
     */
    private int resolveUserLineYear(MemberGaokao gaokao, int currentYear) {
        Short batchDataYear = gaokao.getBatchDataYear();
        if (batchDataYear != null) {
            int y = batchDataYear;
            if (y <= currentYear && y >= currentYear - LINE_LOOKBACK_YEARS) {
                return y;
            }
        }
        return currentYear;
    }

    /** 陈旧衰减：每远 1 年乘 decay，最低不低于 floor */
    private double staleFactor(int distance, double decay, double floor) {
        if (distance <= 0) {
            return 1.0;
        }
        double factor = Math.pow(decay, distance);
        return Math.max(floor, factor);
    }

    private double resolveEffectiveRank(AdmissionGroup group, double fallbackFactor) {
        Integer avgRank = group.getAvgRank();
        if (avgRank != null && avgRank > 0) {
            return avgRank;
        }
        Integer minRank = group.getMinRank();
        if (minRank == null || minRank <= 0) {
            return 0;
        }
        Integer maxRank = group.getMaxRank();
        if (maxRank != null && maxRank > 0 && maxRank < minRank) {
            return (minRank + maxRank) / 2.0;
        }
        return minRank * fallbackFactor;
    }

    /**
     * 识别位次断档年（小年）：某年有效位次相对同组有效位次中位数突变到
     * {@link #RANK_SPIKE_RATIO} 倍以上时，判为偶发断档而非趋势，整年证据剔除。
     *
     * <p>只剔除突变幅度最大的那一年，且要求至少 {@link #MIN_YEARS_FOR_SPIKE_DETECTION}
     * 个有效位次年份；这样连续多年下滑（真实趋势）不会被误判，薄数据也不误杀。</p>
     */
    private Set<Short> detectRankSpikeYears(List<AdmissionGroup> history,
                                            int currentYear,
                                            double[] yearWeights,
                                            double avgRankFallbackFactor) {
        Map<Short, Double> rankByYear = new HashMap<>();
        for (AdmissionGroup group : history) {
            if (group == null || group.getYear() == null) {
                continue;
            }
            int yearAgo = currentYear - group.getYear();
            if (yearAgo < 1 || yearAgo > yearWeights.length || yearWeights[yearAgo - 1] <= 0) {
                continue;
            }
            double effectiveRank = resolveEffectiveRank(group, avgRankFallbackFactor);
            if (effectiveRank > 0) {
                rankByYear.merge(group.getYear(), effectiveRank, Math::max);
            }
        }
        if (rankByYear.size() < MIN_YEARS_FOR_SPIKE_DETECTION) {
            return Collections.emptySet();
        }

        double[] sortedRanks = rankByYear.values().stream()
                .mapToDouble(Double::doubleValue).sorted().toArray();
        int mid = sortedRanks.length / 2;
        double median = sortedRanks.length % 2 == 1
                ? sortedRanks[mid] : (sortedRanks[mid - 1] + sortedRanks[mid]) / 2.0;
        if (median <= 0) {
            return Collections.emptySet();
        }

        short spikeYear = -1;
        double maxRatio = RANK_SPIKE_RATIO;
        for (Map.Entry<Short, Double> entry : rankByYear.entrySet()) {
            double ratio = entry.getValue() / median;
            if (ratio >= maxRatio) {
                maxRatio = ratio;
                spikeYear = entry.getKey();
            }
        }
        return spikeYear > 0 ? Set.of(spikeYear) : Collections.emptySet();
    }

    /** 读取区间内的比率配置，缺失或越界时回退默认值 */
    private double rateOrDefault(BigDecimal value, double fallback, double lower, double upper) {
        if (value == null) {
            return fallback;
        }
        double v = value.doubleValue();
        if (Double.isNaN(v) || v < lower || v > upper) {
            log.warn("算法配置项 {} 越界（允许 {}~{}），回退默认值 {}", v, lower, upper, fallback);
            return fallback;
        }
        return v;
    }

    private boolean isNewGaokao(String province, Short gaokaoYear) {
        return provinceReformService.isNewGaokao(province, gaokaoYear);
    }

    private double asymmetricSigmoid(double ratio, double steepness) {
        if (ratio <= 0) return 0.01;
        double adjusted = ratio < 1.0 ? Math.pow(ratio, 2.2) : ratio;
        return 1.0 / (1.0 + Math.exp(-steepness * (adjusted - 1.0)));
    }

    private double pullToCenter(double score, double strength) {
        strength = Math.min(Math.max(strength, 0.0), 1.0);
        return score * (1 - strength) + 0.5 * strength;
    }

    private double calcVolatility(List<AdmissionGroup> history, int currentYear, int batchLine) {
        if (history.size() < 2 || batchLine <= 0) return 0.5;

        double[] lineDiffs = history.stream()
                .filter(g -> g.getYear() != null && g.getMinScore() != null)
                .filter(g -> {
                    int ago = currentYear - g.getYear();
                    return ago >= 1 && ago <= 5;
                })
                .mapToDouble(g -> g.getMinScore() - batchLine)
                .filter(d -> d > 0)
                .toArray();

        if (lineDiffs.length < 2) return 0.5;

        double avg = 0;
        for (double d : lineDiffs) avg += d;
        avg /= lineDiffs.length;

        if (avg <= 0) return 0.5;

        double variance = 0;
        for (double d : lineDiffs) variance += Math.pow(d - avg, 2);
        variance /= lineDiffs.length;

        double cv = Math.sqrt(variance) / avg;
        return Math.min(cv / 0.35, 1.0);
    }

    private Double calcPlanRatio(List<AdmissionGroup> history, int currentYear) {
        Integer currentPlan = history.stream()
                .filter(g -> g.getYear() != null && g.getYear() == currentYear
                        && g.getAdmissionCount() != null)
                .map(AdmissionGroup::getAdmissionCount)
                .findFirst().orElse(null);

        if (currentPlan == null || currentPlan <= 0) return null;

        double avgHist = history.stream()
                .filter(g -> g.getYear() != null)
                .filter(g -> {
                    int ago = currentYear - g.getYear();
                    return ago >= 1 && ago <= 3 && g.getAdmissionCount() != null && g.getAdmissionCount() > 0;
                })
                .mapToInt(AdmissionGroup::getAdmissionCount)
                .average().orElse(0.0);

        if (avgHist <= 0) return null;
        return currentPlan / avgHist;
    }

    private double applyPlanModifier(double score, double planRatio) {
        if (planRatio <= 0) return score;
        if (planRatio < 0.7) return score * 0.75 + 0.25 * 0.30;
        if (planRatio < 0.9) return score * 0.85 + 0.15 * 0.40;
        // 扩招（计划数显著增加）历史录取数据可比性下降，做保守降权，不抬高录取概率
        if (planRatio > 1.3) return Math.max(score * 0.95 - 0.02, 0.01);
        return score;
    }

    /**
     * 数据质量修正系数。
     *
     * <p>2026 回测结论：原先的"新旧高考比例 ×0.75/0.85/0.92"与"年份数"连乘，
     * 在只有 1 年历史时使 qualityMod≈0.45（把结果拉向 0.5 达 55%），
     * 导致档位只能落在 冲/稳，"保/垫"结构性不可达。
     * 因此取消新旧高考的连乘（跨口径可比性已由"同年归一 + 线陈旧衰减"处理），
     * 并给收缩幅度加上限 {@code qualityPullCap}。</p>
     *
     * @param evidenceYears   真正有证据的年份数（不是历史记录条数）
     * @param completeness    同一份证据内部线差/位次的字段完整度 0~1
     * @param pullCap         收缩幅度上限（0.35 = 最多向 0.5 拉 35%）
     */
    private double calcQualityMod(int evidenceYears, double volatility, double completeness,
                                  double completenessFloor, double pullCap) {
        double mod = 1.0;

        if (evidenceYears <= 0) mod *= 0.40;
        else if (evidenceYears == 1) mod *= 0.60;
        else if (evidenceYears == 2) mod *= 0.78;
        else if (evidenceYears == 3) mod *= 0.88;
        else if (evidenceYears == 4) mod *= 0.95;

        if (volatility > 0.7) mod *= 0.80;
        else if (volatility > 0.5) mod *= 0.90;

        double completenessFactor = completenessFloor + (1.0 - completenessFloor) * completeness;
        mod *= completenessFactor;

        mod = Math.min(Math.max(mod, 0.40), 1.0);
        // 收缩幅度上限：mod 越高 → 越接近原始分
        double minMod = 1.0 - Math.min(Math.max(pullCap, 0.0), 0.9);
        return Math.max(mod, minMod);
    }
}
