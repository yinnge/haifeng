package com.haifeng.common.mapper.algorithm;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.haifeng.common.config.StringListTypeHandler;
import org.apache.ibatis.mapping.ResultMapping;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** 手写 SELECT * 不会套用实体上的 typeHandler：text[] 列 subject_pool 必须显式声明。 */
class ProvinceReformMapperTest {

    private static final MybatisConfiguration CONFIGURATION = new MybatisConfiguration();

    static {
        CONFIGURATION.addMapper(ProvinceReformMapper.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"selectByIdCustom", "selectByIdIgnoreDeleted", "selectPageCustom"})
    void customSelectsMapSubjectPoolWithStringListTypeHandler(String method) {
        ResultMapping subjectPool = CONFIGURATION
                .getMappedStatement(ProvinceReformMapper.class.getName() + "." + method)
                .getResultMaps().get(0).getResultMappings().stream()
                .filter(mapping -> "subject_pool".equals(mapping.getColumn()))
                .findFirst().orElseThrow();

        assertThat(subjectPool.getProperty()).isEqualTo("subjectPool");
        assertThat(subjectPool.getTypeHandler()).isInstanceOf(StringListTypeHandler.class);
    }
}
