-- 将专业录取明细学费原地转换为非负整数（人民币元/年），不改动志愿快照。
-- 仅接受纯数字或带「元/年」后缀的数字；空白转 NULL，其他非空值中止迁移。
CREATE FUNCTION pg_temp.v92_parse_admission_tuition(p_tuition TEXT, p_id BIGINT)
RETURNS INTEGER
LANGUAGE plpgsql
STRICT
AS $$
DECLARE
    -- Unicode White_Space：兼容制表符、不换行空格、全角空格等旧数据。
    v_tuition TEXT := btrim(p_tuition,
        U&' \0009\000A\000B\000C\000D\0085\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000');
    v_digits TEXT;
BEGIN
    IF v_tuition = '' THEN
        RETURN NULL;
    END IF;

    v_digits := substring(v_tuition COLLATE "C" FROM '^([0-9]+)(元/年)?$');
    IF v_digits IS NULL THEN
        RAISE EXCEPTION '无效的专业录取明细学费：id=%, tuition=%', p_id, p_tuition
            USING ERRCODE = '22023';
    END IF;

    -- 直接转换为 INTEGER，超出范围时 PostgreSQL 会报错并回滚迁移。
    RETURN v_digits::INTEGER;
END;
$$;

ALTER TABLE t_admission_major_score
    ALTER COLUMN tuition TYPE INTEGER USING pg_temp.v92_parse_admission_tuition(tuition, id),
    ADD CONSTRAINT chk_ams_tuition_nonnegative CHECK (tuition >= 0);

DROP FUNCTION pg_temp.v92_parse_admission_tuition(TEXT, BIGINT);

COMMENT ON COLUMN t_admission_major_score.tuition IS '学费（人民币元/年，非负整数；NULL 表示未提供）';

CREATE INDEX idx_ams_tuition
    ON t_admission_major_score USING BTREE (tuition)
    WHERE is_deleted = FALSE AND tuition IS NOT NULL;

ANALYZE t_admission_major_score (tuition);
