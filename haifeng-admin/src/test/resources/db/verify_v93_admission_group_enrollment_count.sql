-- Run with psql -X -f on a disposable PostgreSQL 16+ database; no application or live DB needed.
\set ON_ERROR_STOP on
CREATE SCHEMA v93_admission_test;
SET search_path TO v93_admission_test;
\ir ../../../main/resources/db/migration/V7__create_major_tables.sql
\ir ../../../main/resources/db/migration/V11__create_admission_group.sql
\ir ../../../main/resources/db/migration/V12__algorithm_config.sql
\ir ../../../main/resources/db/migration/V48__add_history_jsonb.sql
\ir ../../../main/resources/db/migration/V91__admission_group_add_subject_type.sql
\ir ../../../main/resources/db/migration/V92__admission_major_score_tuition_integer.sql

INSERT INTO t_admission_group (id, university_id, university_name, city_name, year, province, batch, subject_type,
                               group_code, is_deleted)
SELECT n, 1, 'test', 'test', 2025, 'test', 'test', '不分文理', n::text, n = 5
FROM generate_series(1, 6) AS n;

INSERT INTO t_admission_major_score (id, group_id, major_code, major_name, history, is_deleted) VALUES
    (11, 1, '11', 'test', '[{"year":2025,"enrollmentCount":2147483647,"admissionCount":5,"minRank":900},
                            {"year":2025,"enrollmentCount":100,"admissionCount":7,"minRank":800},
                            {"year":2024,"enrollmentCount":4,"admissionCount":1}]', FALSE),
    (12, 1, '12', 'test', '[{"year":"2025","enrollmentCount":"2147483647","admissionCount":9},
                            {"year":2024,"enrollmentCount":0,"admissionCount":2}]', FALSE),
    (13, 1, '13', 'test', '[]', TRUE),
    (21, 2, '21', 'test', '[{"year":2024,"enrollmentCount":31},{"year":2025,"admissionCount":2}]', FALSE),
    (41, 4, '41', 'test', '[{"year":2025,"enrollmentCount":0,"admissionCount":7}]', FALSE),
    (51, 5, '51', 'test', '[{"year":2025,"enrollmentCount":9}]', FALSE);

-- Model preexisting malformed data that bypassed the legacy history trigger. V93 must not
-- invoke that trigger or the legacy score aggregation during backfill.
ALTER TABLE t_admission_major_score DISABLE TRIGGER trg_ams_recalc_group;
INSERT INTO t_admission_major_score (id, group_id, major_code, major_name, history)
VALUES (61, 6, '61', 'test', '{"year":2025,"enrollmentCount":50}');
ALTER TABLE t_admission_major_score ENABLE TRIGGER trg_ams_recalc_group;

CREATE TEMP TABLE old_group_scores AS
SELECT id, to_jsonb(g) - 'updated_at' AS snapshot
FROM t_admission_group g;
\ir ../../../main/resources/db/migration/V93__admission_group_enrollment_count.sql

CREATE FUNCTION assert_enrollment(p_group_id INTEGER, p_expected BIGINT)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE v_actual BIGINT;
BEGIN
    SELECT enrollment_count INTO STRICT v_actual FROM t_admission_group WHERE id = p_group_id;
    IF v_actual IS DISTINCT FROM p_expected THEN
        RAISE EXCEPTION 'group % enrollment_count: expected %, got %', p_group_id, p_expected, v_actual;
    END IF;
END $$;

DO $$
DECLARE v_case RECORD;
BEGIN
    FOR v_case IN SELECT * FROM (VALUES
        (NULL, NULL), ('null', NULL), ('[]', NULL), ('2025', NULL), ('{}', NULL),
        ('[{"year":2024,"enrollmentCount":11},{"year":2025,"admissionCount":7}]', NULL),
        ('[{"year":2025,"enrollmentCount":null},{"year":2025,"enrollmentCount":10}]', NULL),
        ('[{"year":2025,"enrollmentCount":0},{"year":2025,"enrollmentCount":10}]', 0),
        ('[5,{"year":"invalid"},{"year":"2025","enrollmentCount":"12"}]', 12),
        ('[{"year":" 2025 ","enrollmentCount":13}]', 13),
        ('[{"year":2025,"enrollmentCount":-1}]', NULL),
        ('[{"year":2025,"enrollmentCount":2147483648}]', NULL),
        ('[{"year":2025,"enrollmentCount":1.1}]', NULL),
        ('[{"year":2025,"enrollmentCount":"not an integer"}]', NULL),
        ('[{"year":2025,"enrollmentCount":"0x10"}]', NULL),
        ('[{"year":2025,"enrollmentCount":[12]}]', NULL),
        ('[{"year":2025,"enrollmentCount":true}]', NULL)
    ) AS c(input, expected) LOOP
        IF fn_admission_enrollment_count(v_case.input::JSONB, 2025) IS DISTINCT FROM v_case.expected THEN
            RAISE EXCEPTION 'wrong extraction for %: expected %', v_case.input, v_case.expected;
        END IF;
    END LOOP;

    PERFORM assert_enrollment(1, 4294967294);
    PERFORM assert_enrollment(2, NULL);
    PERFORM assert_enrollment(3, NULL);
    PERFORM assert_enrollment(4, 0);
    PERFORM assert_enrollment(5, NULL);
    PERFORM assert_enrollment(6, NULL);
    IF EXISTS (
        SELECT FROM old_group_scores o FULL JOIN t_admission_group g USING (id)
        WHERE o.snapshot IS DISTINCT FROM to_jsonb(g) - 'enrollment_count' - 'updated_at'
    ) THEN
        RAISE EXCEPTION 'V93 backfill changed existing group data other than planned enrollment and its update timestamp';
    END IF;

    UPDATE t_admission_group SET year = 2024 WHERE id = 1;
    PERFORM assert_enrollment(1, 4);
    IF EXISTS (
        SELECT FROM t_admission_group g JOIN old_group_scores o USING (id)
        WHERE id = 1 AND (o.snapshot - 'year') IS DISTINCT FROM
            (to_jsonb(g) - 'year' - 'enrollment_count' - 'updated_at')
    ) THEN
        RAISE EXCEPTION 'group-year edit rewrote existing admission/rank metrics';
    END IF;

    UPDATE t_admission_major_score SET group_id = 2 WHERE id = 11;
    PERFORM assert_enrollment(1, 0);
    PERFORM assert_enrollment(2, NULL); -- The other detail's latest year still has no plan.
    IF NOT EXISTS (SELECT FROM t_admission_group WHERE id = 2 AND admission_count = 14 AND min_rank = 900
                   AND history @> '[{"year":"2024","admissionCount":1}]') THEN
        RAISE EXCEPTION 'legacy aggregates changed when a detail was moved';
    END IF;

    UPDATE t_admission_major_score SET is_deleted = TRUE WHERE id = 21;
    PERFORM assert_enrollment(2, 2147483647);
    INSERT INTO t_admission_major_score (id, group_id, major_code, major_name, history)
    VALUES (22, 2, '22', 'test', '[{"year":2025,"enrollmentCount":2147483648}]');
    PERFORM assert_enrollment(2, NULL);
    UPDATE t_admission_major_score SET history = '[{"year":2025,"enrollmentCount":8}]' WHERE id = 22;
    PERFORM assert_enrollment(2, 2147483655);
    DELETE FROM t_admission_major_score WHERE id IN (11, 22);
    PERFORM assert_enrollment(2, NULL);

    UPDATE t_admission_group SET is_deleted = FALSE WHERE id = 5;
    PERFORM assert_enrollment(5, 9);
END $$;

DROP TABLE old_group_scores;
DROP SCHEMA v93_admission_test CASCADE;
RESET search_path;
