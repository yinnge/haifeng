-- V101__special_channel_cleanup_and_strong_base_fix.sql
-- 1) 特殊通道删除民族班、统招及关联记录（线上无统招时自然 no-op）
-- 2) 通道-大学关联表 year 清理空值后设为 NOT NULL
-- 3) 强基计划科类“综合改革”统一为“不分文理”，存在唯一键冲突时中止迁移

DELETE FROM t_special_channel_university
WHERE channel_code IN (
    SELECT channel_code FROM t_special_channel WHERE channel_name IN ('民族班', '统招')
);
DELETE FROM t_special_channel WHERE channel_name IN ('民族班', '统招');

-- 无法推断年份的旧关联记录直接删除，再收紧非空约束。
DELETE FROM t_special_channel_university WHERE year IS NULL;
ALTER TABLE t_special_channel_university ALTER COLUMN year SET NOT NULL;

DO $$
DECLARE
    conflicts TEXT;
BEGIN
    SELECT string_agg(university_id || '/' || year || '/' || province || '/' || major_name, ', ')
    INTO conflicts
    FROM (
        SELECT university_id, year, province, major_name
        FROM t_strong_base_score
        WHERE subject_type IN ('综合改革', '不分文理')
        GROUP BY university_id, year, province, major_name
        HAVING COUNT(*) FILTER (WHERE subject_type = '综合改革') > 0
           AND COUNT(*) FILTER (WHERE subject_type = '不分文理') > 0
    ) duplicate_keys;

    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 't_strong_base_score 存在综合改革与不分文理重复记录，请人工处理: %', conflicts;
    END IF;
END $$;

UPDATE t_strong_base_score
SET subject_type = '不分文理', updated_at = NOW()
WHERE subject_type = '综合改革';

COMMENT ON COLUMN t_strong_base_score.subject_type IS '科类: 物理类/历史类/理科/文科/不分文理';
