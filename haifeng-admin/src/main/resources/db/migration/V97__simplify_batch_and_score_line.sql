-- ============================================================
-- V97 精简批次字典 + 分数线口径改为备注
--
-- 1. t_batch 只保留「批次名称 -> 资格线类型」的最小映射：
--    province / year / batch_name / eligibility_line_type
--    批次名称直接使用中文全称（如 提前批A类），与专业组/档案里的 batch 对应，
--    不再需要 batch_code、stage、volunteer_mode、group_count、sort_no
-- 2. t_score_line 的 caliber 改为 remark（备注），接收导入 Excel 的「备注」列
-- ============================================================

BEGIN;

DROP INDEX IF EXISTS uk_batch;

ALTER TABLE t_batch
    DROP COLUMN IF EXISTS batch_code,
    DROP COLUMN IF EXISTS stage,
    DROP COLUMN IF EXISTS volunteer_mode,
    DROP COLUMN IF EXISTS group_count,
    DROP COLUMN IF EXISTS sort_no;

CREATE UNIQUE INDEX IF NOT EXISTS uk_batch
    ON t_batch (province, year, batch_name)
    WHERE is_deleted = FALSE;

COMMENT ON COLUMN t_batch.batch_name IS '批次名称（与专业组/档案中的 batch 中文名称对应）';
COMMENT ON COLUMN t_batch.eligibility_line_type IS '该批次资格线类型（关联 t_score_line.line_type）';

ALTER TABLE t_score_line RENAME COLUMN caliber TO remark;
ALTER TABLE t_score_line ALTER COLUMN remark TYPE VARCHAR(200);
COMMENT ON COLUMN t_score_line.remark IS '备注';

COMMIT;
