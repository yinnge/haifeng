-- 计划招生人数与实际录取人数分别存储；只汇总组源年份的有效明细。
ALTER TABLE t_admission_group
    ADD COLUMN enrollment_count BIGINT CHECK (enrollment_count >= 0);

COMMENT ON COLUMN t_admission_group.enrollment_count IS
    '组源年份的计划招生总人数；至少一条有效明细且每条均有计划人数才汇总，0 是有效值；不同于实际录取人数 admission_count';

COMMENT ON COLUMN t_admission_major_score.history IS
    '历史数组: [{year, enrollmentCount, admissionCount, minScore, minRank, avgScore, avgRank, maxScore, maxRank}, ...]；enrollmentCount 为计划招生人数，admissionCount 为实际录取人数';

CREATE FUNCTION fn_admission_enrollment_count(p_history JSONB, p_year INTEGER)
RETURNS INTEGER
LANGUAGE SQL
IMMUTABLE STRICT PARALLEL SAFE
AS $$
    SELECT CASE WHEN btrim(h.entry ->> 'enrollmentCount') ~ '^[0-9]+$'
                     AND pg_input_is_valid(h.entry ->> 'enrollmentCount', 'integer')
                THEN (h.entry ->> 'enrollmentCount')::INTEGER END
    FROM jsonb_array_elements(
        CASE WHEN jsonb_typeof(p_history) = 'array' THEN p_history ELSE '[]'::JSONB END
    ) WITH ORDINALITY AS h(entry, position)
    WHERE CASE WHEN btrim(h.entry ->> 'year') ~ '^[+-]?[0-9]+$'
                    AND pg_input_is_valid(h.entry ->> 'year', 'integer')
               THEN (h.entry ->> 'year')::INTEGER = p_year ELSE FALSE END
    ORDER BY h.position
    LIMIT 1;
$$;

COMMENT ON FUNCTION fn_admission_enrollment_count(JSONB, INTEGER) IS
    '读取指定年份第一条历史记录的非负计划招生人数；缺失或无效返回 NULL，不回退至其他年份或重复条目';

CREATE FUNCTION fn_admission_group_enrollment_count(p_group_id INTEGER, p_year INTEGER)
RETURNS BIGINT
LANGUAGE SQL
STABLE
AS $$
    WITH detail_plans AS MATERIALIZED (
        SELECT fn_admission_enrollment_count(ams.history, p_year) AS plan_count
        FROM t_admission_major_score ams
        WHERE ams.group_id = p_group_id AND ams.is_deleted = FALSE
    )
    -- 空组的 SUM 也是 NULL；有任一明细未知时不写入部分合计。
    SELECT CASE WHEN COUNT(*) = COUNT(plan_count) THEN SUM(plan_count) END
    FROM detail_plans;
$$;

-- 保留 V48 的实际录取人数、分数/位次和 history 聚合口径。
-- 复用现有明细触发器，迁组时仍然重算新旧两组。
CREATE OR REPLACE FUNCTION fn_recalc_group(p_group_id INTEGER)
RETURNS VOID AS $$
DECLARE
    v_major_count       INTEGER;
    v_category_count    INTEGER;
    v_admission_count   INTEGER;
    v_min_score         INTEGER;
    v_min_rank          INTEGER;
    v_max_score         INTEGER;
    v_max_rank          INTEGER;
    v_avg_score         NUMERIC(6,2);
    v_avg_rank          INTEGER;
    v_group_year        INTEGER;
    v_history           JSONB;
BEGIN
    -- 与其它明细变更、组年份编辑串行取数；NO KEY UPDATE 不阻塞外键的 KEY SHARE。
    SELECT year INTO v_group_year
    FROM t_admission_group WHERE id = p_group_id
    FOR NO KEY UPDATE;
    IF NOT FOUND THEN
        RETURN;
    END IF;

    SELECT
        COUNT(*),
        COUNT(DISTINCT LEFT(major_code, 4)),
        SUM((h->>'admissionCount')::int),
        MIN((h->>'minScore')::int),
        MAX((h->>'minRank')::int),
        MAX((h->>'maxScore')::int),
        MIN((h->>'maxRank')::int),
        ROUND(AVG((h->>'avgScore')::numeric), 2),
        ROUND(AVG((h->>'avgRank')::int))
    INTO
        v_major_count, v_category_count, v_admission_count,
        v_min_score, v_min_rank, v_max_score, v_max_rank,
        v_avg_score, v_avg_rank
    FROM t_admission_major_score ams,
         jsonb_array_elements(ams.history) h
    WHERE ams.group_id = p_group_id
      AND ams.is_deleted = FALSE
      AND (h->>'year')::int = v_group_year;

    SELECT jsonb_agg(sub ORDER BY (sub->>'year')::int DESC)
    INTO v_history
    FROM (
        SELECT jsonb_build_object(
            'year',           h->>'year',
            'admissionCount', SUM((h->>'admissionCount')::int),
            'minScore',       MIN((h->>'minScore')::int),
            'minRank',        MAX((h->>'minRank')::int),
            'maxScore',       MAX((h->>'maxScore')::int),
            'maxRank',        MIN((h->>'maxRank')::int),
            'avgScore',       ROUND(AVG((h->>'avgScore')::numeric), 2),
            'avgRank',        ROUND(AVG((h->>'avgRank')::int))
        ) AS sub
        FROM t_admission_major_score ams,
             jsonb_array_elements(ams.history) h
        WHERE ams.group_id = p_group_id
          AND ams.is_deleted = FALSE
        GROUP BY h->>'year'
    ) sub;

    UPDATE t_admission_group
    SET
        major_count      = COALESCE(v_major_count, 0),
        category_count   = COALESCE(v_category_count, 0),
        admission_count  = v_admission_count,
        enrollment_count = fn_admission_group_enrollment_count(p_group_id, v_group_year),
        min_score        = v_min_score,
        min_rank         = v_min_rank,
        max_score        = v_max_score,
        max_rank         = v_max_rank,
        avg_score        = v_avg_score,
        avg_rank         = v_avg_rank,
        history          = COALESCE(v_history, '[]'::JSONB),
        updated_at       = NOW()
    WHERE id = p_group_id;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION fn_recalc_group(INTEGER) IS
    '重算单个专业组的聚合数据（计划招生人数、实际录取人数、专业数、分数/位次等）及录取历史';

-- 只替换 NEW 上的计划数，不追加 UPDATE，也不触发录取历史全量重算。
-- 恢复已软删除的组时也补算，因为迁移只回填有效组。
CREATE FUNCTION fn_on_admission_group_enrollment_source_changed()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.enrollment_count := fn_admission_group_enrollment_count(NEW.id, NEW.year);
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_admission_group_enrollment_source_changed
    BEFORE UPDATE OF year, is_deleted ON t_admission_group
    FOR EACH ROW
    WHEN (OLD.year IS DISTINCT FROM NEW.year OR (OLD.is_deleted AND NOT NEW.is_deleted))
    EXECUTE FUNCTION fn_on_admission_group_enrollment_source_changed();

-- 一次性集合回填，不调用旧录取聚合；保留原数据与未知值。
WITH detail_plans AS MATERIALIZED (
    SELECT g.id AS group_id, fn_admission_enrollment_count(ams.history, g.year) AS plan_count
    FROM t_admission_group g
    JOIN t_admission_major_score ams ON ams.group_id = g.id AND ams.is_deleted = FALSE
    WHERE g.is_deleted = FALSE
), complete_group_plans AS (
    SELECT group_id, SUM(plan_count) AS enrollment_count
    FROM detail_plans
    GROUP BY group_id
    HAVING COUNT(*) = COUNT(plan_count)
)
UPDATE t_admission_group g
SET enrollment_count = p.enrollment_count
FROM complete_group_plans p
WHERE g.id = p.group_id;

-- 匹配 App 默认招生人数降序与后续稳定排序列；不排除未知人数（排在最后）。
CREATE INDEX idx_ag_app_enrollment_count_desc
    ON t_admission_group (province, enrollment_count DESC NULLS LAST, year DESC, min_rank ASC NULLS LAST, id)
    WHERE is_deleted = FALSE;

ANALYZE t_admission_group (enrollment_count);
