-- V100__wish_group_snapshot_plan_type_and_clear_history.sql
-- 志愿专业组快照增加招生类型；当前无用户使用，直接清理全部旧志愿数据，不做历史回填。

ALTER TABLE t_wish_group_snapshot ADD COLUMN IF NOT EXISTS plan_type VARCHAR(50);
COMMENT ON COLUMN t_wish_group_snapshot.plan_type IS '招生类型(中文，来源于创建快照时专业组的 plan_type)';

-- 清理旧快照与引用旧方案的 PDF 报告，避免留下缺字段/指向已删方案的历史记录。
DELETE FROM t_wish_major_snapshot;
DELETE FROM t_wish_group_snapshot;
DELETE FROM t_wish_plan;
DELETE FROM t_pdf_report;
