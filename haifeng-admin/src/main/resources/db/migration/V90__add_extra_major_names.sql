-- V90__add_extra_major_names.sql
-- 招生大类/试验班 → 真实专业名的映射（按招生明细行存储）。
--
-- 背景：
--   招生明细 major_name 存的是「工科试验班」「能源动力类」这类招生大类/试验班名称，
--   并非 t_major 专业库里的标准专业名。点明细跳专业详情、按专业名查组都会落空。
--   同名大类在各校内容不同（哈工大的工科试验班≠北航的工科试验班），因此映射必须
--   绑定在明细行上，不能做成全局 alias→major_id 表。
--
-- 约定：
--   1) extra_major_names 每个元素必须精确等于 t_major.major_name（导入时白名单校验，
--      幻觉名丢弃并告警），否则查组的 && 匹配不到、且无法定位原因。
--   2) 级别（1级=major_name 命中专业库 / 2级=仅 extra_major_names 命中）实时推导，
--      不落库；本列为空即视为 1 级。
--   3) 导入沿用「补空不覆盖」：库中为空且本次 xlsx「二级专业」有值才写入。

BEGIN;

ALTER TABLE t_admission_major_score
    ADD COLUMN IF NOT EXISTS extra_major_names text[];

COMMENT ON COLUMN t_admission_major_score.extra_major_names IS
    '大类/试验班包含的真实专业名数组，元素须精确等于 t_major.major_name；用于按专业名查组与点明细跳详情';

-- 查组 SQL 用 m.extra_major_names && ARRAY[...] 匹配，GIN 默认 array_ops 支持 &&。
CREATE INDEX IF NOT EXISTS idx_ams_extra_major_names_gin
    ON t_admission_major_score USING GIN (extra_major_names)
    WHERE is_deleted = FALSE;

ANALYZE t_admission_major_score;

COMMIT;
