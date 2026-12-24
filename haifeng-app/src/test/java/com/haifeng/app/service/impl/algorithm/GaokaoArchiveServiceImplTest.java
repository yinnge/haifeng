package com.haifeng.app.service.impl.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.haifeng.app.dto.algorithm.GaokaoArchiveSaveDTO;
import com.haifeng.app.vo.algorithm.ReformModelVO;
import com.haifeng.common.entity.algorithm.GaokaoBatch;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.algorithm.ScoreLine;
import com.haifeng.common.entity.algorithm.ScoreRank;
import com.haifeng.common.enums.ScoreRankLookupStatus;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.algorithm.GaokaoBatchMapper;
import com.haifeng.common.mapper.algorithm.MemberGaokaoMapper;
import com.haifeng.common.mapper.algorithm.ScoreLineMapper;
import com.haifeng.common.mapper.algorithm.ScoreRankMapper;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.config.AdmissionGroupConfigService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 档案按省份校验：满分（海南 900 / 上海 660 / 默认 750）、单科标准分（海南 60–300）、
 * 3+3 科目池（浙江含技术）。
 */
class GaokaoArchiveServiceImplTest {

    private static final List<String> ZHEJIANG_POOL = List.of("物理", "化学", "生物", "政治", "历史", "地理", "技术");

    private final MemberGaokaoMapper memberMapper = mock(MemberGaokaoMapper.class);
    private final ProvinceReformService reform = mock(ProvinceReformService.class);
    private final ScoreRankMapper scoreRankMapper = mock(ScoreRankMapper.class);
    private final AdmissionGroupConfigService config = mock(AdmissionGroupConfigService.class);
    private final GaokaoArchiveServiceImpl service = new GaokaoArchiveServiceImpl(
            memberMapper, reform, scoreRankMapper, mock(GaokaoBatchMapper.class), mock(ScoreLineMapper.class), config);

    @BeforeAll
    static void initTableInfoCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MemberGaokao.class);
        TableInfoHelper.initTableInfo(assistant, ScoreRank.class);
        TableInfoHelper.initTableInfo(assistant, GaokaoBatch.class);
        TableInfoHelper.initTableInfo(assistant, ScoreLine.class);
    }

    @BeforeEach
    void setUp() {
        when(config.get()).thenReturn(new AdmissionGroupConfigService.Snapshot((short) 2026, "第四轮"));
        when(reform.getTotalScore(any())).thenReturn(ProvinceReformService.DEFAULT_TOTAL_SCORE);
        when(reform.getSubjectPool(any())).thenReturn(ProvinceReformService.DEFAULT_SUBJECT_POOL);
        when(reform.getReformModel(anyString(), any())).thenReturn("3+1+2");
        when(reform.getReformModel("海南", (short) 2026)).thenReturn("3+3");
        when(reform.getReformModel("上海", (short) 2026)).thenReturn("3+3");
        when(reform.getReformModel("浙江", (short) 2026)).thenReturn("3+3");
        when(reform.getReformModel("山东", (short) 2026)).thenReturn("3+3");
        when(reform.getTotalScore("海南")).thenReturn((short) 900);
        when(reform.isScoreStandardized("海南")).thenReturn(true);
        when(reform.getTotalScore("上海")).thenReturn((short) 660);
        when(reform.getSubjectPool("浙江")).thenReturn(ZHEJIANG_POOL);
    }

    @Test
    void hainanAcceptsStandardScoresAbove750() {
        GaokaoArchiveSaveDTO dto = dto("海南", 880, "物理", "化学", "生物");
        dto.setBatchLineScore(500);
        dto.setScoreMath(280);
        dto.setScorePhysics(290);

        service.saveArchive(dto);

        ArgumentCaptor<MemberGaokao> saved = ArgumentCaptor.forClass(MemberGaokao.class);
        verify(memberMapper).insert(saved.capture());
        assertThat(saved.getValue().getScore()).isEqualTo(880);
        assertThat(saved.getValue().getScoreMath()).isEqualTo(280);
    }

    @Test
    void hainanRejectsStandardSubjectOutside60To300() {
        GaokaoArchiveSaveDTO dto = dto("海南", 800, "物理", "化学", "生物");
        dto.setScoreChinese(50);

        assertRejected(dto, "语文成绩（标准分）须在60-300之间");
    }

    @Test
    void shanghaiRejectsTotalAboveItsFullMark() {
        assertRejected(dto("上海", 700, "物理", "化学", "生物"), "高考总分不能大于660");
    }

    @Test
    void rawScoreProvinceKeepsOriginalSubjectLimits() {
        GaokaoArchiveSaveDTO main = dto("广东", 600, "物理", "化学", "生物");
        main.setScoreMath(151);
        assertRejected(main, "数学成绩须在0-150之间");

        GaokaoArchiveSaveDTO elective = dto("广东", 600, "物理", "化学", "生物");
        elective.setScoreChemistry(101);
        assertRejected(elective, "化学分数须在0-100之间");

        assertRejected(dto("广东", 751, "物理", "化学", "生物"), "高考总分不能大于750");
    }

    @Test
    void zhejiangCanChooseTechnologyAndRecordItsScore() {
        GaokaoArchiveSaveDTO dto = dto("浙江", 650, "物理", "化学", "技术");
        dto.setScoreTechnology(95);

        service.saveArchive(dto);

        ArgumentCaptor<MemberGaokao> saved = ArgumentCaptor.forClass(MemberGaokao.class);
        verify(memberMapper).insert(saved.capture());
        assertThat(saved.getValue().getThirdSubjectType()).isEqualTo("技术");
        assertThat(saved.getValue().getScoreTechnology()).isEqualTo(95);
    }

    @Test
    void technologyIsRejectedOutsideZhejiang() {
        assertRejected(dto("山东", 650, "物理", "化学", "技术"), "3+3模式选考科目只能是物理、化学、生物、政治、历史、地理");

        GaokaoArchiveSaveDTO score = dto("山东", 650, "物理", "化学", "生物");
        score.setScoreTechnology(90);
        assertRejected(score, "山东选考科目不含技术");
    }

    @Test
    void reformModelExposesPoolAndScoreSystem() {
        when(reform.getReformModel("浙江", (short) 2026)).thenReturn("3+3");

        ReformModelVO zhejiang = service.getReformModel("浙江", 2026);
        ReformModelVO hainan = service.getReformModel("海南", 2026);

        assertThat(zhejiang.getSubjects().get("first")).contains("技术").hasSize(7);
        assertThat(zhejiang.getTotalScore()).isEqualTo(750);
        assertThat(zhejiang.getScoreStandardized()).isFalse();
        assertThat(hainan.getTotalScore()).isEqualTo(900);
        assertThat(hainan.getScoreStandardized()).isTrue();
    }

    @Test
    void rankLookupRejectsScoreAboveProvinceFullMark() {
        assertThatThrownBy(() -> service.getRank("上海", 2026, "不分文理", 661, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("投档总分不能大于660");
        verify(scoreRankMapper, never()).selectOne(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rankLookupUsesTotalScoreWithPolicyBonus() {
        ScoreRank rank = new ScoreRank();
        rank.setRank(1200);
        rank.setSameScoreCount(35);
        rank.setYear((short) 2026);
        when(scoreRankMapper.selectOne(any())).thenReturn(rank);

        var result = service.getRank("广东", 2026, "物理类", 600, 10);

        assertThat(result.getTotalScore()).isEqualTo(610);
        assertThat(result.getLookupStatus()).isEqualTo(ScoreRankLookupStatus.FOUND);
        assertThat(result.getRank()).isEqualTo(1200);
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ScoreRank>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(scoreRankMapper).selectOne(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("score");
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains((short) 610);
    }

    @Test
    void rankLookupNotFoundReturnsTriState() {
        var result = service.getRank("广东", 2026, "物理类", 599, null);
        assertThat(result.getLookupStatus()).isEqualTo(ScoreRankLookupStatus.NOT_FOUND);
        assertThat(result.getMessage()).isEqualTo("位次未知，概率不可用");
        assertThat(result.getRank()).isNull();
    }

    @Test
    void rankLookupOutOfRangeReturnsTriState() {
        when(scoreRankMapper.selectMinScore("广东", (short) 2026, "物理类")).thenReturn(100);
        var result = service.getRank("广东", 2026, "物理类", 80, null);
        assertThat(result.getLookupStatus()).isEqualTo(ScoreRankLookupStatus.OUT_OF_RANGE);
        assertThat(result.getMessage()).isEqualTo("分数低于分段表最低段");
        assertThat(result.getRank()).isNull();
    }

    @Test
    void policyBonusRejectsTotalAboveProvinceFullMark() {
        GaokaoArchiveSaveDTO dto = dto("上海", 655, "物理", "化学", "生物");
        dto.setPolicyBonus(10);
        assertRejected(dto, "投档总分不能大于660");
    }

    @Test
    void saveArchiveComputesScoreAboveLineWithPolicyBonus() {
        GaokaoArchiveSaveDTO dto = dto("广东", 600, "物理", "化学", "生物");
        dto.setPolicyBonus(10);

        service.saveArchive(dto);

        ArgumentCaptor<MemberGaokao> saved = ArgumentCaptor.forClass(MemberGaokao.class);
        verify(memberMapper).insert(saved.capture());
        assertThat(saved.getValue().getPolicyBonus()).isEqualTo(10);
        assertThat(saved.getValue().getScoreAboveLine()).isEqualTo(210);
        assertThat(saved.getValue().effectiveTotalScore()).isEqualTo(610);
    }

    @Test
    void saveArchiveRejectsInvalidEnumValue() {
        GaokaoArchiveSaveDTO dto = dto("广东", 600, "物理", "化学", "生物");
        dto.setVisionType("不合法视力类型");
        assertRejected(dto, "vision_type取值不合法");
    }

    private void assertRejected(GaokaoArchiveSaveDTO dto, String message) {
        assertThatThrownBy(() -> service.saveArchive(dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(message);
        verify(memberMapper, never()).insert(any(MemberGaokao.class));
    }

    private static GaokaoArchiveSaveDTO dto(String province, int score, String first, String second, String third) {
        GaokaoArchiveSaveDTO dto = new GaokaoArchiveSaveDTO();
        dto.setGaokaoProvince(province);
        dto.setScore(score);
        dto.setRank(1000);
        dto.setSubjectType(first);
        dto.setSecondSubjectType(second);
        dto.setThirdSubjectType(third);
        dto.setBatch("本科批");
        dto.setBatchDataYear((short) 2025);
        dto.setBatchLineScore(400);
        return dto;
    }
}
