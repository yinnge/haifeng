package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.entity.algorithm.GaokaoConfig;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.entity.algorithm.ProvinceConfig;
import com.haifeng.common.service.algorithm.safety.dto.SafetyBatchContext;
import com.haifeng.common.service.algorithm.safety.dto.SafetyCalcResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisStringCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 专业组「组级安全系数」结果缓存。
 *
 * <p>安全系数只取决于「档案 + 省份/全局算法配置 + 该组的专业明细」，与分页、筛选区间无关，
 * 因此可以按 {@code (档案指纹, groupId)} 缓存。效果：</p>
 * <ul>
 *   <li>按档位筛选时，翻页/重复查询只需读缓存，不再重复加载专业明细与重算；</li>
 *   <li>同档案的不同筛选条件（改院校名、改城市）也能复用已算出的组级结果。</li>
 * </ul>
 *
 * <p><b>为什么区分 exact：</b>档位筛选会做"上界剪枝"——一旦某个专业的安全系数 ≥ 区间上界，
 * 整组必然不匹配，可以立刻停止计算。此时得到的值只是组级最大值的<b>下界</b>（还有专业没算），
 * 不能当作精确值展示，但可以安全地用于"下界 ≥ 上界 ⇒ 排除"的判定。
 * 所以缓存条目带 {@code exact} 标记：{@code false} 表示下界，只允许用于排除，
 * 一旦需要"是否命中"的确定结论就必须重算成精确值。</p>
 *
 * <p>指纹里带上省份配置与全局算法配置的 {@code version}，后台改配置后立即失效；
 * 另外仍保留 10 分钟 TTL 兜底（招生计划导入会改变明细数据）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupSafetyCache {

    private static final String GROUP_KEY_PREFIX = "haifeng:algo:group-safety:";
    private static final String MAJOR_KEY_PREFIX = "haifeng:algo:major-safety:";
    /** 字段分隔符：正文里不可能出现的控制字符，避免说明文案里含分隔符导致解析错位 */
    private static final char SEP = '\u0001';
    private static final long TTL_MINUTES = 10;
    /** 单次 pipeline 写入的键数量上限，避免一次请求攒太多命令占内存 */
    private static final int CACHE_WRITE_CHUNK = 1000;

    private final StringRedisTemplate redisTemplate;

    /**
     * 缓存条目：{@code exact=true} 是组级最大安全系数的精确值；
     * {@code exact=false} 是"上界剪枝"得到的中途下界，只能用于判定排除。
     */
    public record CachedSafety(SafetyCalcResult result, boolean exact) {

        public static CachedSafety exact(SafetyCalcResult result) {
            return new CachedSafety(result, true);
        }

        public static CachedSafety lowerBound(SafetyCalcResult result) {
            return new CachedSafety(result, false);
        }
    }

    /**
     * 计算档案指纹：覆盖安全系数计算的全部输入（档案字段 + 触发的约束 + 配置版本）。
     */
    public String fingerprint(MemberGaokao gaokao, List<String> userConstraints, SafetyBatchContext ctx) {
        StringBuilder sb = new StringBuilder(256);
        sb.append(nz(gaokao.getGaokaoYear())).append('|')
                .append(nz(gaokao.getGaokaoProvince())).append('|')
                .append(nz(gaokao.getScore())).append('|')
                .append(nz(gaokao.getPolicyBonus())).append('|')
                .append(nz(gaokao.getRank())).append('|')
                .append(nz(gaokao.getSubjectType())).append('|')
                .append(nz(gaokao.getSecondSubjectType())).append('|')
                .append(nz(gaokao.getThirdSubjectType())).append('|')
                .append(nz(gaokao.getBatchLineScore())).append('|')
                .append(nz(gaokao.getBatchDataYear())).append('|')
                .append(nz(gaokao.getScoreAboveLine())).append('|')
                .append(nz(gaokao.getReformModel())).append('|');

        // 约束触发结果受大量健康/政治面貌等字段影响，直接以最终 code 列表作为指纹输入，
        // 避免漏掉某个字段导致不同用户命中同一份缓存
        if (userConstraints != null && !userConstraints.isEmpty()) {
            List<String> sorted = new ArrayList<>(userConstraints);
            Collections.sort(sorted);
            sb.append(String.join(",", sorted));
        }
        sb.append('|');

        if (ctx != null) {
            GaokaoConfig config = ctx.getGaokaoConfig();
            sb.append(config != null ? nz(config.getVersion()) : "-").append('|');
            ProvinceConfig provinceConfig = ctx.getProvinceConfig();
            sb.append(provinceConfig != null ? nz(provinceConfig.getVersion()) : "-");
        }
        return sha256Hex(sb.toString());
    }

    /**
     * 批量读取组级安全系数；Redis 异常时返回空 map，调用方按"未命中"处理（降级为现算）。
     */
    public Map<Integer, CachedSafety> getAll(String fingerprint, List<Integer> groupIds) {
        return getAll(GROUP_KEY_PREFIX, fingerprint, groupIds);
    }

    Map<Integer, CachedSafety> getMajors(String fingerprint, List<Integer> majorIds) {
        return getAll(MAJOR_KEY_PREFIX, fingerprint, majorIds);
    }

    private Map<Integer, CachedSafety> getAll(String keyPrefix, String fingerprint, List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            List<String> keys = new ArrayList<>(ids.size());
            for (Integer id : ids) {
                keys.add(key(keyPrefix, fingerprint, id));
            }
            List<String> values = redisTemplate.opsForValue().multiGet(keys);
            if (values == null) {
                return Collections.emptyMap();
            }
            Map<Integer, CachedSafety> result = new HashMap<>(ids.size());
            for (int i = 0; i < ids.size(); i++) {
                String value = values.get(i);
                if (value == null) {
                    continue;
                }
                CachedSafety decoded = decode(value);
                if (decoded != null) {
                    result.put(ids.get(i), decoded);
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("读取安全系数缓存失败，本次降级为现算", e);
            return Collections.emptyMap();
        }
    }

    /**
     * 回写组级安全系数。
     * <p>
     * 用 pipeline 批量下发 SET：冷启动时一次筛选可能算出上千个组，
     * 逐条 {@code set} 会产生同样数量的 Redis 往返（本地 ~0.3ms/次，跨机房更贵）。
     * Redis 异常只记日志，不影响主流程。
     */
    public void putAll(String fingerprint, Map<Integer, CachedSafety> results) {
        putAll(GROUP_KEY_PREFIX, fingerprint, results);
    }

    /** 明细与组的 ID 可能相同，必须使用独立命名空间。明细缓存只存精确值。 */
    void putMajors(String fingerprint, Map<Integer, CachedSafety> results) {
        putAll(MAJOR_KEY_PREFIX, fingerprint, results);
    }

    private void putAll(String keyPrefix, String fingerprint, Map<Integer, CachedSafety> results) {
        if (results == null || results.isEmpty()) {
            return;
        }
        long ttlSeconds = TimeUnit.MINUTES.toSeconds(TTL_MINUTES);
        RedisSerializer<String> serializer = redisTemplate.getStringSerializer();
        try {
            List<Map.Entry<Integer, CachedSafety>> entries = new ArrayList<>(results.entrySet());
            for (int from = 0; from < entries.size(); from += CACHE_WRITE_CHUNK) {
                List<Map.Entry<Integer, CachedSafety>> chunk =
                        entries.subList(from, Math.min(from + CACHE_WRITE_CHUNK, entries.size()));
                redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                    RedisStringCommands commands = connection.stringCommands();
                    for (Map.Entry<Integer, CachedSafety> entry : chunk) {
                        Integer id = entry.getKey();
                        CachedSafety cached = entry.getValue();
                        if (id == null || cached == null || cached.result() == null) {
                            continue;
                        }
                        commands.setEx(
                                serializer.serialize(key(keyPrefix, fingerprint, id)),
                                ttlSeconds,
                                serializer.serialize(encode(cached)));
                    }
                    return null;
                });
            }
        } catch (Exception e) {
            log.warn("写入组级安全系数缓存失败", e);
        }
    }

    private String key(String prefix, String fingerprint, Integer id) {
        return prefix + fingerprint + ':' + id;
    }

    private String encode(CachedSafety cached) {
        SafetyCalcResult result = cached.result();
        String level = result.getSafetyLevel() != null ? result.getSafetyLevel().toPlainString() : "";
        return level + SEP
                + nz(result.getLevelShort()) + SEP
                + (result.isDataSufficient() ? '1' : '0') + SEP
                + (cached.exact() ? '1' : '0') + SEP
                + nz(result.getSafetyDescription()) + SEP
                + (result.isFirstYear() ? '1' : '0');
    }

    /**
     * 解析缓存值。兼容旧格式（4 段无 exact、5 段无 firstYear）：旧版本视为 exact=true、firstYear=false。
     */
    private CachedSafety decode(String value) {
        String[] parts = value.split(String.valueOf(SEP), -1);
        boolean legacy = parts.length == 4 || parts.length == 5;
        if (parts.length != 6 && !legacy) {
            return null;
        }
        try {
            BigDecimal level = parts[0].isEmpty() ? null : new BigDecimal(parts[0]);
            boolean exact = legacy || "1".equals(parts[3]);
            String description = parts.length == 4 ? parts[3] : parts[4];
            boolean firstYear = !legacy && "1".equals(parts[5]);
            SafetyCalcResult result = SafetyCalcResult.builder()
                    .safetyLevel(level)
                    .levelShort(parts[1])
                    .dataSufficient("1".equals(parts[2]))
                    .safetyDescription(description)
                    .firstYear(firstYear)
                    .build();
            return new CachedSafety(result, exact);
        } catch (NumberFormatException e) {
            log.warn("解析组级安全系数缓存失败: {}", value);
            return null;
        }
    }

    private static String nz(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            // 极端情况下退化为明文哈希，长度可控且不影响功能
            return Integer.toHexString(text.hashCode());
        }
    }
}
