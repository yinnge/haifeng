package com.haifeng.common.service.algorithm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.haifeng.common.entity.algorithm.ProvinceReform;
import com.haifeng.common.mapper.algorithm.ProvinceReformMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 省份新高考改革字典服务。
 *
 * <p>数据源 {@code t_province_reform} 是人工维护的小字典（全国仅 30 余行），
 * 但安全系数计算是"逐专业"粒度的：{@link #isNewGaokao} 原先每次调用都查一次库，
 * 一次档位筛选（全省数千个专业）就会打出数千条同样的 SQL —— 实测这是专业组
 * 档位筛选慢的主因（本地 2856 个专业 ≈ 7.7 秒全耗在这里）。</p>
 *
 * <p>因此按省份做进程内缓存（与 {@code BatchLineResolver} 同一套做法）。
 * admin 是独立进程，改字典无法跨进程 evict，故 TTL 取 5 分钟：字典极少变动，
 * 后台改完最迟 5 分钟生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProvinceReformService {

    /** 字典缓存 TTL：改革年份属静态数据，只用 TTL 兜底（admin 改完最迟 5 分钟生效） */
    private static final long CACHE_TTL_MILLIS = 5 * 60 * 1000L;

    /** 未配置满分时的默认值（全国卷 750） */
    public static final short DEFAULT_TOTAL_SCORE = 750;
    /** 3+3 默认选考科目池（六选三） */
    public static final List<String> DEFAULT_SUBJECT_POOL = List.of("物理", "化学", "生物", "政治", "历史", "地理");
    /** 科目池允许出现的全部科目（浙江七选三多一门技术），与 V95 的 chk_pr_subject_pool 一致 */
    public static final List<String> ALL_ELECTIVE_SUBJECTS =
            List.of("物理", "化学", "生物", "政治", "历史", "地理", "技术");

    private final ProvinceReformMapper provinceReformMapper;

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * 判断某省某年是否已实行新高考
     * 区间逻辑：倒序遍历该省所有改革记录，找到第一个 reformYear <= gaokaoYear 的
     * 若找到 → 新高考（不管是 3+3 还是 3+1+2）
     * 若找不到（用户年份在所有改革之前）→ 旧高考
     */
    public boolean isNewGaokao(String province, Short gaokaoYear) {
        if (province == null || gaokaoYear == null) return false;

        List<ProvinceReform> reforms = loadByProvince(province);
        for (int i = reforms.size() - 1; i >= 0; i--) {
            ProvinceReform reform = reforms.get(i);
            if (reform.getReformYear() != null && gaokaoYear >= reform.getReformYear()) {
                return true;
            }
        }

        return false;
    }

    /**
     * 获取某省某年适用的改革年份
     * 用于判断历史录取数据属于新高考还是旧高考
     * 返回最接近且小于等于 targetYear 的改革年份
     * 若所有改革年份都大于 targetYear，返回第一个改革年份（最早的那个）
     * 若没有任何改革记录，返回 null
     */
    public Short getEffectiveReformYear(String province, Short targetYear) {
        if (province == null) return null;

        List<ProvinceReform> reforms = loadByProvince(province);
        if (reforms.isEmpty()) return null;

        // 倒序遍历，找到第一个 reformYear <= targetYear
        for (int i = reforms.size() - 1; i >= 0; i--) {
            ProvinceReform reform = reforms.get(i);
            if (reform.getReformYear() != null && targetYear != null
                    && targetYear >= reform.getReformYear()) {
                return reform.getReformYear();
            }
        }

        // targetYear 在所有改革之前，返回最早的改革年份作为"改革起点"
        return reforms.get(0).getReformYear();
    }

    /**
     * 获取某省最早的改革年份（用于判断历史录取数据是否属于新高考）
     * 列表已按 reformYear 升序，取首条即可（等价于原 MIN(reform_year) 查询）
     */
    public Short getEarliestReformYear(String province) {
        if (province == null) return null;
        List<ProvinceReform> reforms = loadByProvince(province);
        if (reforms.isEmpty()) return null;
        return reforms.get(0).getReformYear();
    }

    /**
     * 获取某省某年适用的改革模式
     * 与 GaokaoArchiveServiceImpl 中的 determineReformModel 逻辑一致
     */
    public String getReformModel(String province, Short gaokaoYear) {
        if (province == null || gaokaoYear == null) {
            return "传统文理";
        }

        List<ProvinceReform> reforms = loadByProvince(province);
        if (reforms.isEmpty()) {
            return "传统文理";
        }

        for (int i = reforms.size() - 1; i >= 0; i--) {
            ProvinceReform reform = reforms.get(i);
            if (reform.getReformYear() == null) {
                return "传统文理";
            }
            if (gaokaoYear >= reform.getReformYear()) {
                return reform.getReformModel();
            }
        }

        return "传统文理";
    }

    /**
     * 高考总分满分（海南 900 / 上海 660 / 默认 750）。仅用于输入校验，不参与安全系数计算。
     */
    public short getTotalScore(String province) {
        ProvinceReform latest = latest(province);
        return latest != null && latest.getTotalScore() != null && latest.getTotalScore() > 0
                ? latest.getTotalScore() : DEFAULT_TOTAL_SCORE;
    }

    /**
     * 单科成绩是否为标准分（海南）。标准分不是原始分，不能做「数学 ≥ 120」这类单科判断。
     */
    public boolean isScoreStandardized(String province) {
        ProvinceReform latest = latest(province);
        return latest != null && Boolean.TRUE.equals(latest.getScoreStandardized());
    }

    /**
     * 3+3 选考科目池：未配置时为默认六科，浙江为七选三（含技术）。
     */
    public List<String> getSubjectPool(String province) {
        ProvinceReform latest = latest(province);
        List<String> pool = latest == null ? null : latest.getSubjectPool();
        return pool == null || pool.isEmpty() ? DEFAULT_SUBJECT_POOL : Collections.unmodifiableList(pool);
    }

    /** 清空本进程缓存（admin 修改改革配置后调用；其它进程仍靠 TTL 兜底） */
    public void evictCache() {
        cache.clear();
    }

    /** 该省最新一条改革记录（列表按改革年份升序） */
    private ProvinceReform latest(String province) {
        if (province == null) return null;
        List<ProvinceReform> reforms = loadByProvince(province);
        return reforms.isEmpty() ? null : reforms.get(reforms.size() - 1);
    }

    /**
     * 按省份读取改革记录（升序），命中进程内缓存则不查库。
     * 查询失败时降级为空列表（等价于"无改革记录"），且不写入缓存，避免把故障缓存 5 分钟。
     */
    private List<ProvinceReform> loadByProvince(String province) {
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(province);
        if (cached != null && now - cached.loadedAt < CACHE_TTL_MILLIS) {
            return cached.reforms;
        }

        List<ProvinceReform> reforms;
        try {
            reforms = provinceReformMapper.selectList(
                    new LambdaQueryWrapper<ProvinceReform>()
                            .eq(ProvinceReform::getProvince, province)
                            .eq(ProvinceReform::getIsDeleted, false)
                            .orderByAsc(ProvinceReform::getReformYear)
            );
        } catch (Exception e) {
            log.warn("查询省份改革字典失败，本次按无改革记录处理: province={}", province, e);
            return Collections.emptyList();
        }

        List<ProvinceReform> immutable = reforms == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(reforms);
        cache.put(province, new CacheEntry(immutable, now));
        return immutable;
    }

    private record CacheEntry(List<ProvinceReform> reforms, long loadedAt) {
    }
}
