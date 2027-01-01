-- ============================================================
-- V106 专业组科类归一：按专业组年份（统一年份）的改革模式统一口径
--
-- 背景：导入校验按 Excel 分数年份（scoreYear）校验科类，但专业组固定写到统一年份
--       （默认 2026）。2024 年旧高考省份上传的 文科/理科 会挂到 2026 年的
--       3+1+2 专业组上；C 端按统一年份只开放 物理类/历史类，导致这些组不可见。
--
-- 处理：
--   1. 按 t_province_reform + g.year 推导专业组年份的改革模式：
--      - 3+1+2：文科 -> 历史类，理科 -> 物理类；
--      - 3+3  ：所有科类 -> 不分文理；
--      - 传统文理/未配置：保持不变。
--   2. 若目标业务键（大学、年份、省份、批次、目标科类、组代码）已存在其他记录，
--      无法直接 UPDATE（会触发 uk_admission_group 唯一约束），跳过并输出提示，
--      留给人工合并/清理后重试。
--   3. 新高考专业组明细上遗留的 subjects=['文科']/['理科'] 只是传统科类标记，
--      统一清空为「不限」，避免 C 端 APP_GROUP_SUBJECT_MATCH 继续按旧科类拦截。
--   4. 全量重算专业组聚合字段（组级 subjects/requirement_type 展示并集）。
-- ============================================================

BEGIN;

CREATE TEMP TABLE tmp_ag_subject_migration ON COMMIT DROP AS
WITH mapped AS (
    SELECT
        g.id,
        g.university_id,
        g.year,
        g.province,
        g.batch,
        g.group_code,
        g.subject_type,
        CASE
            WHEN pr.reform_year IS NOT NULL
                 AND g.year >= pr.reform_year
                 AND COALESCE(pr.reform_model, '传统文理') = '3+1+2' THEN
                CASE g.subject_type
                    WHEN '文科' THEN '历史类'
                    WHEN '理科' THEN '物理类'
                    ELSE g.subject_type
                END
            WHEN pr.reform_year IS NOT NULL
                 AND g.year >= pr.reform_year
                 AND pr.reform_model = '3+3' THEN '不分文理'
            ELSE g.subject_type
        END AS target_subject_type
    FROM t_admission_group g
    LEFT JOIN t_province_reform pr
           ON pr.province = g.province
          AND pr.is_deleted = FALSE
)
SELECT
    id,
    university_id,
    year,
    province,
    batch,
    group_code,
    subject_type,
    target_subject_type,
    COUNT(*) OVER (
        PARTITION BY university_id, year, province, batch, group_code, target_subject_type
    ) AS target_count
FROM mapped;

DO $$
DECLARE
    v_conflict_count INTEGER;
    v_samples TEXT;
BEGIN
    SELECT COUNT(*)
    INTO v_conflict_count
    FROM tmp_ag_subject_migration
    WHERE target_count > 1
      AND subject_type <> target_subject_type;

    IF v_conflict_count > 0 THEN
        SELECT string_agg(
                   format('id=%s(%s/%s/%s/%s/组%s) %s->%s',
                          id, province, year, batch, university_id, group_code,
                          subject_type, target_subject_type),
                   ', ' ORDER BY id
               )
        INTO v_samples
        FROM (
            SELECT id, university_id, year, province, batch, group_code, subject_type, target_subject_type
            FROM tmp_ag_subject_migration
            WHERE target_count > 1
              AND subject_type <> target_subject_type
            ORDER BY id
            LIMIT 20
        ) s;

        RAISE NOTICE 'V106: 有 % 个专业组归一后会与同业务键记录冲突，已跳过更新，请人工合并/清理后重试。示例: %',
            v_conflict_count, v_samples;
    END IF;
END $$;

UPDATE t_admission_group g
SET subject_type = m.target_subject_type,
    updated_at = NOW()
FROM tmp_ag_subject_migration m
WHERE g.id = m.id
  AND m.target_count = 1
  AND g.subject_type <> m.target_subject_type;

-- 新高考口径下旧的文/理科标记不属于选科要求，清空为不限
UPDATE t_admission_major_score ams
SET subjects = ARRAY[]::TEXT[],
    requirement_type = '不限',
    updated_at = NOW()
FROM t_admission_group g
JOIN t_province_reform pr
  ON pr.province = g.province
 AND pr.is_deleted = FALSE
WHERE ams.group_id = g.id
  AND ams.is_deleted = FALSE
  AND g.subject_type IN ('物理类', '历史类', '不分文理')
  AND pr.reform_year IS NOT NULL
  AND g.year >= pr.reform_year
  AND COALESCE(pr.reform_model, '传统文理') IN ('3+1+2', '3+3')
  AND ams.subjects IN (ARRAY['文科'], ARRAY['理科'])
  AND COALESCE(NULLIF(BTRIM(ams.requirement_type), ''), '不限') IN ('不限', '必选1');

DROP TABLE tmp_ag_subject_migration;

SELECT fn_recalc_all_groups();

ANALYZE t_admission_group;
ANALYZE t_admission_major_score;

COMMIT;
