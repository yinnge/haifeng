package com.haifeng.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 专业组 / 录取数据「统一年份」配置。
 *
 * <p>背景：同一专业组（大学+省份+批次+组代码）的录取分数来自多个年份的爬虫数据。
 * 系统不再按年份把专业组拆成多条，而是全表统一使用本常量作为 {@code t_admission_group.year}，
 * 各真实分数年份以明细 {@code history[].year} 跨年累积。这样一条专业组即可展示近五年历史分数。</p>
 *
 * <p>改年份时（例如 2026 → 2027）：先修改配置值，再按迁移 SQL 刷全表 group.year，
 * 并把新一年分数导入到已有组的 history 中。配置与库内年份必须保持一致。;</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "haifeng.admission")
public class AdmissionYearProperties {

    /**
     * 专业组统一年份（默认 2026）。参与查询窗口 [year-4, year] 与专业组建组年份。
     */
    private Short unifiedYear = 2026;
}
