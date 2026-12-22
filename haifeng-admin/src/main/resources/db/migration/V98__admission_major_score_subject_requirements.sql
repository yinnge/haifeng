-- V98 选科限制下沉到专业明细；专业组保留展示用的并集聚合。
-- 科目统一限定为 7 门（物理/化学/生物/政治/历史/地理/技术，含浙江「技术」），
-- 后续 4+3 等 3+3 变体沿用同一科目池，不再新增改革模式。

BEGIN;

ALTER TABLE t_admission_major_score
    ADD COLUMN subjects TEXT[] DEFAULT '{}',
    ADD COLUMN requirement_type VARCHAR(10) DEFAULT '不限';

ALTER TABLE t_admission_major_score
    ADD CONSTRAINT chk_ams_req_type
    CHECK (requirement_type IN ('不限', '2选1', '3选1', '必选1', '必选2', '必选3'));

CREATE INDEX idx_ams_subjects_gin ON t_admission_major_score USING GIN (subjects);
CREATE INDEX idx_ams_req_type ON t_admission_major_score (requirement_type) WHERE is_deleted = FALSE;

COMMENT ON COLUMN t_admission_major_score.subjects IS '选科科目数组（如：{物理,化学}），7门科目池含技术';
COMMENT ON COLUMN t_admission_major_score.requirement_type IS '选科要求类型：不限/2选1/3选1/必选1/必选2/必选3；精确匹配以明细为准';

-- 在 V93 的聚合口径上补充组级选科展示并集。
-- 注意：组级 subjects/requirement_type 仅作展示聚合，不再用于选科筛选判定；
-- 考生选科是否可报由明细级规则决定（见 APP_GROUP_SUBJECT_MATCH 与 SubjectMatcher）。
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
    v_subjects          TEXT[];
    v_requirement_type  VARCHAR(10);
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

    -- 组级科目 = 所有有效明细科目的去重并集（固定字典序，便于稳定展示）
    SELECT COALESCE(ARRAY(
        SELECT DISTINCT u.subject
        FROM t_admission_major_score ams,
             unnest(COALESCE(ams.subjects, ARRAY[]::TEXT[])) AS u(subject)
        WHERE ams.group_id = p_group_id
          AND ams.is_deleted = FALSE
        ORDER BY u.subject
    ), ARRAY[]::TEXT[])
    INTO v_subjects;

    -- 组级类型仅作展示：含「不限」明细或空组展示「不限」；
    -- 明细规则完全一致且并集科目数与类型匹配时沿用该类型；其余按并集科目数给宽松展示值。
    WITH normalized AS (
        SELECT COALESCE(NULLIF(BTRIM(ams.requirement_type), ''), '不限') AS req_type
        FROM t_admission_major_score ams
        WHERE ams.group_id = p_group_id
          AND ams.is_deleted = FALSE
    )
    SELECT CASE
        WHEN COUNT(*) = 0 THEN '不限'
        WHEN BOOL_OR(req_type = '不限') THEN '不限'
        WHEN COUNT(DISTINCT req_type) = 1
             AND cardinality(v_subjects) = CASE MIN(req_type)
                 WHEN '必选1' THEN 1 WHEN '2选1' THEN 2 WHEN '必选2' THEN 2
                 WHEN '3选1' THEN 3 WHEN '必选3' THEN 3 ELSE 0 END
             THEN MIN(req_type)
        WHEN cardinality(v_subjects) = 1 THEN '必选1'
        WHEN cardinality(v_subjects) = 2 THEN '2选1'
        WHEN cardinality(v_subjects) = 3 THEN '3选1'
        ELSE '不限'
    END
    INTO v_requirement_type
    FROM normalized;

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
        subjects         = v_subjects,
        requirement_type = v_requirement_type,
        updated_at       = NOW()
    WHERE id = p_group_id;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION fn_recalc_group(INTEGER) IS
    '重算单个专业组的聚合数据（计划招生人数、实际录取人数、专业数、分数/位次、录取历史及选科展示并集）';

COMMIT;
