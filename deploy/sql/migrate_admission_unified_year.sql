-- ============================================================
-- 专业组「统一年份」改造 —— 存量数据迁移脚本（手动执行，非 Flyway）
--
-- 背景：改造前同一专业组按招生年份拆成多条（24/25/26 各一条），
--       每条明细 history 只有自己那一年，导致查询只出单年数据。
-- 改造后：专业组跨年唯一（业务键 = 大学+省份+批次+组代码），
--       group.year 统一为常量（默认 2026，见 haifeng.admission.unified-year），
--       真实分数年份记在 t_admission_major_score.history[].year。
--
-- ⚠️ 本脚本不可逆，执行前务必备份：
--     pg_dump -Fc -t t_admission_group -t t_admission_major_score <db> > admission_backup.dump
--
-- 二选一，推荐【方案 A：清库重导】。
-- ============================================================


-- ############################################################
-- 方案 A（推荐）：清空两张表，用新模板重新导入所有年份 xlsx
-- -------------------------------------------------------------
-- 前置：所有 xlsx 的表头「年份」已改名为「分数年份」（值不变，仍是 2024/2025/2026）。
-- 导入时：group.year 自动写统一常量，history[].year 写每行的分数年份，
--         同一专业组的三年数据自动累积到同一条组的明细 history 中。
-- 优点：最干净、零脏数据、端到端验证新逻辑。
-- ############################################################

-- A1. 清空（先明细后主表；如有外键依赖先确认）
TRUNCATE TABLE t_admission_major_score RESTART IDENTITY;
TRUNCATE TABLE t_admission_group RESTART IDENTITY;

-- A2. 随后在后台「专业组导入」逐个重新上传改造后的 xlsx（24/25/26 全部）。
--     注意：不要用旧的「年份」表头文件，否则分数年份解析为 null 会整批校验失败。


-- ############################################################
-- 方案 B（备选）：原地合并存量三条组为一条（不重导 xlsx）
-- -------------------------------------------------------------
-- 适用：无法重导，需在库内把同组代码的多条组合并。
-- 逻辑：每组保留最新年份那条组 id，其余组的明细 history 合并进来后删除。
-- ⚠️ 涉及 JSONB 按年份去重 + group_id 改挂 + 唯一约束，请先在备份库演练。
-- ############################################################

BEGIN;

-- B1. 建临时映射：逻辑组键 -> 保留的最新组 id / 要删除的旧组 id
--     逻辑组键 = university_id + province + batch + group_code（不含年份）
CREATE TEMP TABLE _ag_keep ON COMMIT DROP AS
SELECT university_id, province, batch, group_code,
       MAX(year)                       AS keep_year,
       (array_agg(id ORDER BY year DESC))[1] AS keep_id
FROM t_admission_group
WHERE is_deleted = FALSE
GROUP BY university_id, province, batch, group_code;

-- B2. 合并明细 history：把旧组的 history 条目并入保留组同专业明细（按年份去重，先到保留组的为准）
--     a) 先处理「保留组里已有该专业」的情况：追加旧组独有的年份
WITH dup_major AS (
    SELECT k.keep_id,
           om.major_code,
           om.history AS dup_history
    FROM t_admission_group old
    JOIN _ag_keep k
      ON k.university_id = old.university_id AND k.province = old.province
     AND k.batch = old.batch AND k.group_code = old.group_code
    JOIN t_admission_major_score om ON om.group_id = old.id AND om.is_deleted = FALSE
    WHERE old.is_deleted = FALSE AND old.id <> k.keep_id
)
UPDATE t_admission_major_score km
SET history = COALESCE(km.history, '[]'::jsonb) || (
        SELECT COALESCE(jsonb_agg(e), '[]'::jsonb)
        FROM jsonb_array_elements(dup_major.dup_history) e
        WHERE NOT EXISTS (
            SELECT 1 FROM jsonb_array_elements(COALESCE(km.history, '[]'::jsonb)) ke
            WHERE ke->>'year' = e->>'year'
        )
    ),
    updated_at = NOW()
FROM dup_major
WHERE km.group_id = dup_major.keep_id
  AND km.major_code = dup_major.major_code
  AND km.is_deleted = FALSE;

--     b) 再处理「保留组里没有该专业」的情况：把旧组明细整条改挂到保留组
UPDATE t_admission_major_score om
SET group_id = k.keep_id, updated_at = NOW()
FROM t_admission_group old
JOIN _ag_keep k
  ON k.university_id = old.university_id AND k.province = old.province
 AND k.batch = old.batch AND k.group_code = old.group_code
WHERE om.group_id = old.id AND om.is_deleted = FALSE
  AND old.is_deleted = FALSE AND old.id <> k.keep_id
  AND NOT EXISTS (
      SELECT 1 FROM t_admission_major_score km
      WHERE km.group_id = k.keep_id AND km.major_code = om.major_code AND km.is_deleted = FALSE
  );

-- B3. 软删多余的旧组（保留每组最新那条）
UPDATE t_admission_group old
SET is_deleted = TRUE, updated_at = NOW()
FROM _ag_keep k
WHERE k.university_id = old.university_id AND k.province = old.province
  AND k.batch = old.batch AND k.group_code = old.group_code
  AND old.id <> k.keep_id AND old.is_deleted = FALSE;

-- B4. 全表 group.year 刷成统一常量（与 haifeng.admission.unified-year 一致；改年份时同理）
UPDATE t_admission_group
SET year = 2026, updated_at = NOW()
WHERE is_deleted = FALSE AND year <> 2026;

-- B5. 重算聚合字段（major_count / 分数区间等，走项目已有的 stored procedure）
--     注意：fn_recalc_group 只统计 history 中 year = group.year 的条目。
--     若合并后某组 history 里没有 2026 年条目（只有 24/25），其聚合冗余字段会为空——
--     这不影响安全系数算法（算法直接读 history 全量），仅影响 admin 列表展示。
--     如需展示非空的当年聚合，请补导一份 2026 分数年份的数据。
SELECT fn_recalc_all_groups();

COMMIT;

-- ############################################################
-- 明年来了（如 2027）的增量流程，无需清库：
--   1) 把配置 haifeng.admission.unified-year 改成 2027（app + admin 两端），
--      前端 FIXED_GAOKAO_YEAR 同步改成 2027；
--   2) 执行：UPDATE t_admission_group SET year = 2027 WHERE is_deleted = FALSE;
--   3) 后台导入新一年 xlsx（表头「分数年份」= 2027），会自动追加到已有组的 history；
--   4) 重算聚合：SELECT fn_recalc_all_groups();
-- ############################################################
