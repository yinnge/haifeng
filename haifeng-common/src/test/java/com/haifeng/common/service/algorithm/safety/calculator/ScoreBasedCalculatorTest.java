package com.haifeng.common.service.algorithm.safety.calculator;

import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.GaokaoConfig;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.service.algorithm.config.GaokaoConfigCache;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.safety.BatchLineResolver;
import com.haifeng.common.service.algorithm.safety.dto.BaseScoreResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 安全系数"缺失数据兜底"与线差口径测试：
 * 1) 全空历史不得输出具体系数（必须判数据不足）；
 * 2) 证据按年份衰减权重统计，1 条陈旧数据不足以支撑结论；
 * 3) 中位位次缺失时用 (最低+最高)/2；两者都缺才用可配置系数；
 * 4) 线差按"历史年份自己的批次线"计算；线为 0 视为缺失；
 * 5) 质量收缩有上限，薄数据不能把结果压死在 0.5（否则永远没有"保"）。
 */
@ExtendWith(MockitoExtension.class)
class ScoreBasedCalculatorTest {

    private static final short USER_YEAR = 2026;
    private static final String BATCH = "本科批";

    @Mock
    private ProvinceReformService provinceReformService;

    @Mock
    private GaokaoConfigCache gaokaoConfigCache;

    @Mock
    private BatchLineResolver batchLineResolver;

    @InjectMocks
    private ScoreBasedCalculator calculator;

    @BeforeEach
    void setUp() {
        lenient().when(provinceReformService.isNewGaokao(anyString(), any())).thenReturn(true);
        // 默认：线表里没有对应批次 → 计算器回退到档案里存的线
        lenient().when(batchLineResolver.resolve(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(null);
    }

    private GaokaoConfig config(String avgRankFallbackFactor) {
        return GaokaoConfig.builder()
                .id((short) 1)
                .defaultDensityK(new BigDecimal("0.150"))
                .defaultLineSteepness(new BigDecimal("2.80"))
                .defaultRankSteepness(new BigDecimal("2.40"))
                .newGaokaoLineWeight(new BigDecimal("0.42"))
                .newGaokaoRankWeight(new BigDecimal("0.50"))
                .oldGaokaoLineWeight(new BigDecimal("0.62"))
                .oldGaokaoRankWeight(new BigDecimal("0.30"))
                .weightSoftGroup(new BigDecimal("0.6"))
                .weightSoftBoth(new BigDecimal("0.3"))
                .yearWeights(Arrays.asList(
                        new BigDecimal("1.00"), new BigDecimal("0.80"), new BigDecimal("0.60"),
                        new BigDecimal("0.40"), new BigDecimal("0.20")))
                .avgRankFallbackFactor(new BigDecimal(avgRankFallbackFactor))
                .minEvidenceCoverage(new BigDecimal("0.30"))
                .completenessFloor(new BigDecimal("0.55"))
                .qualityPullCap(new BigDecimal("0.35"))
                .lineStalenessDecay(new BigDecimal("0.85"))
                .lineStalenessFloor(new BigDecimal("0.60"))
                .build();
    }

    /** 只提供位次（不提供线差），避免线差/波动/计划修正干扰断言 */
    private MemberGaokao gaokao() {
        return MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .rank(20000)
                .build();
    }

    private AdmissionGroup history(int year, Integer minRank, Integer avgRank, Integer maxRank) {
        return AdmissionGroup.builder()
                .year((short) year)
                .minRank(minRank)
                .avgRank(avgRank)
                .maxRank(maxRank)
                .build();
    }

    @Test
    @DisplayName("批次线按科类查询：3+1+2 首选历史 → 历史类（档案原值『历史』在线表中查不到）")
    void batchLineLookupUsesSubjectCategoryNotRawFirstSubject() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao archive = gaokao();
        archive.setReformModel("3+1+2");

        calculator.calculate(archive, List.of(history(USER_YEAR - 1, 20000, null, null)), null, null, BATCH);

        verify(batchLineResolver, atLeastOnce()).resolve(eq("山西"), eq("历史类"), eq(BATCH), anyInt());
        verify(batchLineResolver, never()).resolve(anyString(), eq("历史"), anyString(), anyInt());
    }

    @Test
    @DisplayName("历史年份批次线按该年改革模式归一科类：2026 历史类考生查 2024 河南数据用文科线")
    void historicalYearBatchLineUsesThatYearsReformModelCategory() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        when(provinceReformService.getReformModel("河南", (short) 2024)).thenReturn("传统文理");
        when(provinceReformService.getReformModel("河南", (short) 2025)).thenReturn("3+1+2");
        MemberGaokao archive = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("河南")
                .subjectType("历史")
                .score(600)
                .batchLineScore(500)
                .rank(20000)
                .build();
        List<AdmissionGroup> history = List.of(
                AdmissionGroup.builder().year((short) 2024).minScore(540).minRank(20000).build(),
                AdmissionGroup.builder().year((short) 2025).minScore(550).minRank(19000).build());

        BaseScoreResult result = calculator.calculate(archive, history, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        verify(batchLineResolver).resolve("河南", "文科", BATCH, 2024);
        verify(batchLineResolver).resolve("河南", "历史类", BATCH, 2025);
    }

    @Test
    @DisplayName("历史记录全是空壳：判为数据不足，不给具体系数")
    void allEmptyHistoryIsInsufficient() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = new ArrayList<>();
        for (int year = USER_YEAR - 1; year >= USER_YEAR - 5; year--) {
            history.add(history(year, null, null, null));
        }

        BaseScoreResult result = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(result.isInsufficient()).isTrue();
        assertThat(result.getCoverage()).isZero();
        assertThat(result.getReason()).contains("最低分/最低位次");
    }

    @Test
    @DisplayName("只有 1 条陈旧年份的数据：覆盖率 0.8/3.0 < 0.30，判为数据不足")
    void singleOldYearIsInsufficient() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = Collections.singletonList(
                history(USER_YEAR - 2, 20000, null, null));

        BaseScoreResult result = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(result.isInsufficient()).isTrue();
        assertThat(result.getCoverage()).isLessThan(0.30);
    }

    @Test
    @DisplayName("近 1 年有完整位次：覆盖率 1.0/3.0，正常输出系数")
    void recentYearIsEnough() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = Collections.singletonList(
                history(USER_YEAR - 1, 20000, 19000, 18000));

        BaseScoreResult result = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        assertThat(result.getCoverage()).isBetween(0.30, 1.0);
        assertThat(result.getScore()).isBetween(0.01, 0.99);
    }

    @Test
    @DisplayName("中位位次缺失但有最高位次：用 (最低+最高)/2，与直接给中位位次结果一致")
    void missingAvgRankUsesRangeMidpoint() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));

        BaseScoreResult withAvgRank = calculator.calculate(gaokao(),
                List.of(history(USER_YEAR - 1, 20000, 19000, 18000)), null, null, BATCH);
        BaseScoreResult withoutAvgRank = calculator.calculate(gaokao(),
                List.of(history(USER_YEAR - 1, 20000, null, 18000)), null, null, BATCH);

        assertThat(withoutAvgRank.getScore()).isEqualTo(withAvgRank.getScore());
    }

    @Test
    @DisplayName("中位/最高位次都缺失：兜底系数 0.95 比 0.85 更接近真实中位，分数应更高")
    void configurableFallbackFactor() {
        List<AdmissionGroup> history = List.of(history(USER_YEAR - 1, 20000, null, null));

        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        BaseScoreResult withDefault = calculator.calculate(gaokao(), history, null, null, BATCH);

        when(gaokaoConfigCache.get()).thenReturn(config("0.850"));
        BaseScoreResult withLegacy = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(withDefault.isInsufficient()).isFalse();
        assertThat(withLegacy.isInsufficient()).isFalse();
        assertThat(withDefault.getScore()).isGreaterThan(withLegacy.getScore());
    }

    @Test
    @DisplayName("用户档案既无位次也无省控线：判为数据不足，而不是返回 0.5")
    void missingUserProfileIsInsufficient() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao noRank = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .build();

        BaseScoreResult result = calculator.calculate(noRank,
                List.of(history(USER_YEAR - 1, 20000, 19000, 18000)), null, null, BATCH);

        assertThat(result.isInsufficient()).isTrue();
        assertThat(result.getReason()).contains("位次");
    }

    @Test
    @DisplayName("省控线为 0 视为缺失：不得算出 minScore-0 的假线差")
    void zeroBatchLineIsTreatedAsMissing() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao withZeroLine = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .score(600)
                .batchLineScore(0)
                .rank(20000)
                .build();
        MemberGaokao noLineAtAll = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .rank(20000)
                .build();
        List<AdmissionGroup> history = List.of(
                AdmissionGroup.builder().year((short) (USER_YEAR - 1))
                        .minScore(560).minRank(18000).build(),
                AdmissionGroup.builder().year((short) (USER_YEAR - 2))
                        .minScore(550).minRank(19000).build());

        BaseScoreResult withZero = calculator.calculate(withZeroLine, history, null, null, BATCH);
        BaseScoreResult withoutLine = calculator.calculate(noLineAtAll, history, null, null, BATCH);

        // 线=0 与"根本没有线"必须完全等价（线差分量被禁用，只剩位次）
        assertThat(withZero.isInsufficient()).isFalse();
        assertThat(withZero.getScore()).isEqualTo(withoutLine.getScore());
        assertThat(withZero.getCompleteness()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    @DisplayName("线差按历史年份自己的批次线计算：用当年线比统一用用户线更保守/更激进，结果必须不同")
    void historyLineUsesOwnYear() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = List.of(
                AdmissionGroup.builder().year((short) 2024).minScore(560).minRank(5000).build(),
                AdmissionGroup.builder().year((short) 2025).minScore(570).minRank(4500).build());
        MemberGaokao user = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .batchDataYear((short) 2025)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .score(600)
                .rank(20000)
                .build();

        // A：同年归一（2024 用 2024 的线 400，2025 用 2025 的线 443）
        lenient().when(batchLineResolver.resolve(anyString(), anyString(), anyString(), anyInt()))
                .thenAnswer(inv -> {
                    int year = inv.getArgument(3);
                    if (year == 2025) return new BatchLineResolver.ResolvedLine(443, 2025, 0);
                    if (year == 2024) return new BatchLineResolver.ResolvedLine(400, 2024, 0);
                    return null;
                });
        BaseScoreResult perYear = calculator.calculate(user, history, null, null, BATCH);

        // B：跨年混算（所有历史年都减用户那条 2025 的线 443）
        lenient().when(batchLineResolver.resolve(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(new BatchLineResolver.ResolvedLine(443, 2025, 0));
        BaseScoreResult sameLine = calculator.calculate(user, history, null, null, BATCH);

        assertThat(perYear.isInsufficient()).isFalse();
        assertThat(sameLine.isInsufficient()).isFalse();
        // 2024 的线更低 → 历史线差更大 → 对同一用户更"难" → 分数更低
        assertThat(perYear.getScore()).isLessThan(sameLine.getScore());
    }

    @Test
    @DisplayName("质量收缩有上限：只有 1 年历史且位次远优于历史时，仍可输出\"保\"级（>0.70）")
    void qualityPullIsCapped() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao strong = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .rank(500)
                .build();

        BaseScoreResult result = calculator.calculate(strong,
                List.of(history(USER_YEAR - 1, 20000, 19000, 18000)), null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        assertThat(result.getScore()).isGreaterThan(0.70);
    }

    @Test
    @DisplayName("算法全局配置缺失：判为数据不足，不猜测")
    void missingConfigIsInsufficient() {
        when(gaokaoConfigCache.get()).thenReturn(null);

        BaseScoreResult result = calculator.calculate(gaokao(),
                List.of(history(USER_YEAR - 1, 20000, 19000, 18000)), null, null, BATCH);

        assertThat(result.isInsufficient()).isTrue();
    }

    @Test
    @DisplayName("用户档案没有省控线时只剩位次分量：完整度按\"期望的分量\"算")
    void singleComponentProfileIsFullyComplete() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = List.of(history(USER_YEAR - 1, 20000, 19000, 18000));

        BaseScoreResult result = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        assertThat(result.getCompleteness()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    @DisplayName("有最低分但缺最低位次：同一年只拿到一半字段，完整度应下降")
    void partialFieldsLowerCompleteness() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao withLine = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .score(600)
                .batchLineScore(500)
                .rank(20000)
                .build();
        List<AdmissionGroup> history = List.of(
                AdmissionGroup.builder().year((short) (USER_YEAR - 1)).minScore(560).build(),
                AdmissionGroup.builder().year((short) (USER_YEAR - 2)).minScore(550).build());

        BaseScoreResult result = calculator.calculate(withLine, history, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        assertThat(result.getCompleteness()).isCloseTo(0.5, within(1e-9));
    }

    @Test
    @DisplayName("位次断档（小年）整年剔除：30000→60000→31000 的得分与直接删掉该年完全一致，且覆盖率下降")
    void rankSpikeYearIsExcluded() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> withSpike = List.of(
                history(USER_YEAR - 1, 30000, null, null),
                history(USER_YEAR - 2, 60000, null, null),
                history(USER_YEAR - 3, 31000, null, null));
        List<AdmissionGroup> withoutSpike = List.of(
                history(USER_YEAR - 1, 30000, null, null),
                history(USER_YEAR - 3, 31000, null, null));

        BaseScoreResult actual = calculator.calculate(gaokao(), withSpike, null, null, BATCH);
        BaseScoreResult baseline = calculator.calculate(gaokao(), withoutSpike, null, null, BATCH);

        assertThat(actual.isInsufficient()).isFalse();
        assertThat(actual.getScore()).isEqualTo(baseline.getScore());
        assertThat(actual.getCoverage()).isEqualTo(baseline.getCoverage());
        // 剔除 2024 后只剩 1.00+0.60 权重，低于三年全参与的 2.40
        assertThat(actual.getCoverage()).isCloseTo(1.60 / 3.00, within(1e-9));
    }

    @Test
    @DisplayName("断档年连同年线差一起剔除：剔除结果与不含该年（含完整度、覆盖率）完全一致")
    void rankSpikeYearExcludesLineDiffToo() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao withLine = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR)
                .gaokaoProvince("山西")
                .subjectType("历史")
                .score(600)
                .batchLineScore(500)
                .rank(20000)
                .build();
        List<AdmissionGroup> withSpike = List.of(
                AdmissionGroup.builder().year((short) (USER_YEAR - 1)).minScore(580).minRank(30000).build(),
                AdmissionGroup.builder().year((short) (USER_YEAR - 2)).minScore(520).minRank(60000).build(),
                AdmissionGroup.builder().year((short) (USER_YEAR - 3)).minScore(575).minRank(31000).build());
        List<AdmissionGroup> withoutSpike = List.of(
                AdmissionGroup.builder().year((short) (USER_YEAR - 1)).minScore(580).minRank(30000).build(),
                AdmissionGroup.builder().year((short) (USER_YEAR - 3)).minScore(575).minRank(31000).build());

        BaseScoreResult actual = calculator.calculate(withLine, withSpike, null, null, BATCH);
        BaseScoreResult baseline = calculator.calculate(withLine, withoutSpike, null, null, BATCH);

        assertThat(actual.isInsufficient()).isFalse();
        assertThat(actual.getScore()).isEqualTo(baseline.getScore());
        assertThat(actual.getCoverage()).isEqualTo(baseline.getCoverage());
        assertThat(actual.getCompleteness()).isEqualTo(baseline.getCompleteness());
    }

    @Test
    @DisplayName("连续多年位次下滑是真实趋势，不按断档误杀（覆盖率保留全部3年权重）")
    void steadyDownwardTrendIsNotExcluded() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> trend = List.of(
                history(USER_YEAR - 1, 30000, null, null),
                history(USER_YEAR - 2, 38000, null, null),
                history(USER_YEAR - 3, 45000, null, null));

        BaseScoreResult result = calculator.calculate(gaokao(), trend, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        // (1.00 + 0.80 + 0.60) / 3.00 = 0.80，三年全部参与
        assertThat(result.getCoverage()).isCloseTo(0.80, within(1e-9));
    }

    @Test
    @DisplayName("只有2年历史时无参照系，不触发断档判定")
    void twoYearsNeverTriggerSpikeDetection() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        List<AdmissionGroup> history = List.of(
                history(USER_YEAR - 1, 30000, null, null),
                history(USER_YEAR - 2, 60000, null, null));

        BaseScoreResult result = calculator.calculate(gaokao(), history, null, null, BATCH);

        assertThat(result.isInsufficient()).isFalse();
        // (1.00 + 0.80) / 3.00 = 0.60，两年全部参与
        assertThat(result.getCoverage()).isCloseTo(0.60, within(1e-9));
    }

    @Test
    @DisplayName("政策加分计入线差：投档总分提高后安全系数不低于无加分")
    void policyBonusRaisesLineDiff() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        MemberGaokao base = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR).gaokaoProvince("山西").subjectType("历史")
                .score(600).batchLineScore(500).rank(20000).build();
        MemberGaokao withBonus = MemberGaokao.builder()
                .gaokaoYear(USER_YEAR).gaokaoProvince("山西").subjectType("历史")
                .score(600).policyBonus(10).batchLineScore(500).rank(20000).build();
        List<AdmissionGroup> history = List.of(
                history(USER_YEAR - 1, 30000, null, null),
                history(USER_YEAR - 2, 32000, null, null),
                history(USER_YEAR - 3, 31000, null, null));

        BaseScoreResult without = calculator.calculate(base, history, null, null, BATCH);
        BaseScoreResult bonus = calculator.calculate(withBonus, history, null, null, BATCH);

        assertThat(without.isInsufficient()).isFalse();
        assertThat(bonus.isInsufficient()).isFalse();
        assertThat(bonus.getScore()).isGreaterThan(without.getScore());
    }

    @Test
    @DisplayName("扩招（当年计划数显著高于历史均值）做保守降权，不抬高录取概率")
    void enrollmentExpansionLowersScore() {
        when(gaokaoConfigCache.get()).thenReturn(config("0.950"));
        AdmissionGroup h1 = history(USER_YEAR - 1, 30000, null, null);
        h1.setAdmissionCount(10);
        AdmissionGroup h2 = history(USER_YEAR - 2, 32000, null, null);
        h2.setAdmissionCount(10);
        AdmissionGroup currentNormal = history(USER_YEAR, 30000, null, null);
        currentNormal.setAdmissionCount(10);
        AdmissionGroup currentExpanded = history(USER_YEAR, 30000, null, null);
        currentExpanded.setAdmissionCount(30);

        BaseScoreResult normal = calculator.calculate(gaokao(), List.of(currentNormal, h1, h2), null, null, BATCH);
        BaseScoreResult expanded = calculator.calculate(gaokao(), List.of(currentExpanded, h1, h2), null, null, BATCH);

        assertThat(normal.isInsufficient()).isFalse();
        assertThat(expanded.isInsufficient()).isFalse();
        assertThat(expanded.getScore()).isLessThan(normal.getScore());
    }
}
