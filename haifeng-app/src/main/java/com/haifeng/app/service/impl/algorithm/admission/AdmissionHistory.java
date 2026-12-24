package com.haifeng.app.service.impl.algorithm.admission;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haifeng.app.vo.algorithm.admission.AdmissionMajorPageVO;
import com.haifeng.app.vo.algorithm.admission.YearScoreVO;
import com.haifeng.common.entity.algorithm.AdmissionGroup;
import com.haifeng.common.entity.algorithm.AdmissionMajorScore;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 专业组、组内明细及跨组明细对历史记录使用同一个年份窗口。 */
@Slf4j
@Component
@RequiredArgsConstructor
class AdmissionHistory {
    static final int YEAR_LOOKBACK = 4;
    private static final TypeReference<List<Map<String, Object>>> HISTORY_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    List<YearScoreVO> scores(Object history, short sourceYear) {
        return recent(history, sourceYear).map(h -> YearScoreVO.builder()
                .year(year(h))
                .minScore(intVal(h, "minScore"))
                .minRank(intVal(h, "minRank"))
                .avgScore(decimal(h, "avgScore"))
                .avgRank(intVal(h, "avgRank"))
                .maxScore(intVal(h, "maxScore"))
                .maxRank(intVal(h, "maxRank"))
                .admissionCount(intVal(h, "admissionCount"))
                .enrollmentCount(intVal(h, "enrollmentCount"))
                .build()).toList();
    }

    /** 判断专业在近 4 年窗口内是否有任何历史录取条目（不要求分数/位次字段完整） */
    boolean hasHistory(AdmissionMajorScore major, short sourceYear) {
        return recent(major == null ? null : major.getHistory(), sourceYear).findAny().isPresent();
    }

    List<AdmissionGroup> forSafety(AdmissionMajorScore major, short sourceYear) {
        return recent(major.getHistory(), sourceYear).map(h -> AdmissionGroup.builder()
                .year(year(h))
                .minScore(intVal(h, "minScore"))
                .minRank(intVal(h, "minRank"))
                .avgScore(decimal(h, "avgScore"))
                .avgRank(intVal(h, "avgRank"))
                .maxScore(intVal(h, "maxScore"))
                .maxRank(intVal(h, "maxRank"))
                .admissionCount(intVal(h, "admissionCount"))
                .build()).toList();
    }

    AdmissionMajorPageVO majorView(AdmissionMajorScore major, SafetyCalcResult safety, short sourceYear) {
        // 禁报原因优先于首年招生判断；仅无历史且非禁报时标首年招生
        boolean firstYear = safety.isFirstYear()
                || (!"禁".equals(safety.getLevelShort()) && !hasHistory(major, sourceYear));
        String description = firstYear && safety.getSafetyLevel() == null
                ? SafetyCalcResult.firstYear().getSafetyDescription()
                : safety.getSafetyDescription();
        return AdmissionMajorPageVO.builder()
                .id(major.getId())
                .safetyLevel(safety.getSafetyLevel())
                .levelShort(safety.getLevelShort())
                .safetyDescription(description)
                .firstYear(firstYear)
                .majorCode(major.getMajorCode())
                .majorName(major.getMajorName())
                .extraMajorNames(major.getExtraMajorNames() == null ? Collections.emptyList() : major.getExtraMajorNames())
                .educationLevel(major.getEducationLevel())
                .duration(major.getDuration())
                .tuition(major.getTuition())
                .description(major.getDescription())
                .constraints(major.getConstraints() == null ? Collections.emptyList() : major.getConstraints())
                .subjects(major.getSubjects() == null ? Collections.emptyList() : major.getSubjects())
                .requirementType(major.getRequirementType())
                .historyScores(scores(major.getHistory(), sourceYear))
                .build();
    }

    private Stream<Map<String, Object>> recent(Object history, short sourceYear) {
        return parse(history).stream()
                .filter(h -> intVal(h, "year") != null && intVal(h, "year") >= sourceYear - YEAR_LOOKBACK)
                .sorted((a, b) -> Integer.compare(intVal(b, "year"), intVal(a, "year")))
                .limit(YEAR_LOOKBACK + 1L);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parse(Object history) {
        if (history == null) {
            return List.of();
        }
        if (history instanceof List<?>) {
            return (List<Map<String, Object>>) history;
        }
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(history.toString(), HISTORY_TYPE);
            return parsed == null ? List.of() : parsed;
        } catch (Exception e) {
            log.warn("解析录取历史 JSON 失败", e);
            return List.of();
        }
    }

    private Short year(Map<String, Object> history) {
        Integer year = intVal(history, "year");
        return year == null ? null : year.shortValue();
    }

    private Integer intVal(Map<String, Object> history, String key) {
        Object value = history.get(key);
        if (value == null) {
            return null;
        }
        try {
            return value instanceof Number number ? number.intValue() : Integer.valueOf(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal decimal(Map<String, Object> history, String key) {
        Object value = history.get(key);
        return value == null ? null : new BigDecimal(value.toString());
    }
}
