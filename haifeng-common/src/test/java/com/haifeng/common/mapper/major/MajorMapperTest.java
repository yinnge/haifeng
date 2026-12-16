package com.haifeng.common.mapper.major;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MajorMapperTest {

    private static final MybatisConfiguration CONFIGURATION = new MybatisConfiguration();

    static {
        CONFIGURATION.addMapper(MajorMapper.class);
    }

    @Test
    void typedStatsBindTheExactTypeAndExcludeBlankCategories() {
        BoundSql query = CONFIGURATION.getMappedStatement(MajorMapper.class.getName() + ".countByCategoryAndType")
                .getBoundSql(Map.of("majorType", "职业本科"));

        assertThat(query.getSql().replaceAll("\\s+", " ")).contains(
                "WHERE status = 1 AND major_type = ? AND major_category ~ '[^[:space:]]'",
                "GROUP BY major_category ORDER BY COUNT(*) DESC, major_category");
        assertThat(query.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("majorType");
    }
}
