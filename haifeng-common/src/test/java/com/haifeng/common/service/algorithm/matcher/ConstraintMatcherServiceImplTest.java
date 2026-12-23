package com.haifeng.common.service.algorithm.matcher;

import com.haifeng.common.entity.algorithm.ConstraintDict;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.mapper.algorithm.ConstraintDictMapper;
import com.haifeng.common.mapper.algorithm.MemberGaokaoMapper;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.matcher.operator.OperatorStrategyFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 标准分省份（海南）的单科成绩不是原始分：引用单科成绩的约束整条不触发，其余约束照常。
 */
class ConstraintMatcherServiceImplTest {

    private final ConstraintDictMapper dictMapper = mock(ConstraintDictMapper.class);
    private final ProvinceReformService reform = mock(ProvinceReformService.class);
    private ConstraintMatcherServiceImpl matcher;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        ValueOperations<String, Object> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenReturn(null);

        OperatorStrategyFactory factory = new OperatorStrategyFactory();
        factory.init();
        matcher = new ConstraintMatcherServiceImpl(mock(MemberGaokaoMapper.class), dictMapper, factory,
                new FieldValueExtractor(), redis, reform);

        when(dictMapper.selectActiveList()).thenReturn(List.of(
                rule("MATH_LOW", "score_math", "LT", "120", null, null, null),
                // 附加条件引用单科：同样整条跳过
                rule("MALE_LOW_EN", "gender", "EQ", "男", "score_foreign_language", "LT", "100"),
                // NE 遇到 null 会返回 true：若只把单科值置空会被误判为触发
                rule("PHY_NE", "score_physics", "NE", "100", null, null, null),
                rule("COLOR_BLIND", "is_color_blind", "IS_TRUE", null, null, null, null)));
        when(reform.isScoreStandardized("海南")).thenReturn(true);
    }

    @Test
    void standardizedProvinceSkipsEveryRuleReferencingSubjectScores() {
        MemberGaokao hainan = archive("海南");

        assertThat(matcher.matchConstraints(hainan)).containsExactly("COLOR_BLIND");
    }

    @Test
    void rawScoreProvinceStillEvaluatesSubjectScoreRules() {
        MemberGaokao guangdong = archive("广东");

        assertThat(matcher.matchConstraints(guangdong))
                .containsExactly("MATH_LOW", "MALE_LOW_EN", "PHY_NE", "COLOR_BLIND");
    }

    private static MemberGaokao archive(String province) {
        return MemberGaokao.builder().gaokaoProvince(province).gender("男").isColorBlind(true)
                .scoreMath(110).scoreForeignLanguage(90).scorePhysics(80).build();
    }

    private static ConstraintDict rule(String code, String field, String op, String value,
                                       String extraField, String extraOp, String extraValue) {
        return ConstraintDict.builder().code(code).checkField(field).checkOperator(op).checkValue(value)
                .extraField(extraField).extraOperator(extraOp).extraValue(extraValue).build();
    }
}
