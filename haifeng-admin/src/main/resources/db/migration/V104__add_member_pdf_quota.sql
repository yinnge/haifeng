-- V104__add_member_pdf_quota.sql
-- PDF 报告导出配额由「每日 api_number 次」改为「付费开通/续费或授予老师时发放 api_number 次，不按日重置」。
--   t_member.pdf_quota       当前剩余可用次数
--   t_member.pdf_quota_total 累计获赠次数（用于展示 累计/已用/剩余）
--   member_orders.granted_pdf_quota 记录该订单实际发放次数，撤销订单时按此精确回收

ALTER TABLE t_member
    ADD COLUMN IF NOT EXISTS pdf_quota INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS pdf_quota_total INTEGER NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_member.pdf_quota IS '剩余PDF报告导出次数（付费开通/续费或授予老师时按api_number发放，不按日重置）';
COMMENT ON COLUMN t_member.pdf_quota_total IS '累计获赠PDF报告导出次数';

ALTER TABLE member_orders
    ADD COLUMN IF NOT EXISTS granted_pdf_quota INTEGER NOT NULL DEFAULT 0;

COMMENT ON COLUMN member_orders.granted_pdf_quota IS '该订单支付成功后发放的PDF导出次数（撤销订单时回收）';

-- 系统尚未上线，无需为存量 VIP / 老师补发；新发放统一走付费成功与授予老师入口

-- 一致性约束：剩余次数非负且不超过累计获赠
ALTER TABLE t_member ADD CONSTRAINT chk_member_pdf_quota CHECK (pdf_quota >= 0);
ALTER TABLE t_member ADD CONSTRAINT chk_member_pdf_quota_total CHECK (pdf_quota_total >= 0);
ALTER TABLE t_member ADD CONSTRAINT chk_member_pdf_quota_le_total CHECK (pdf_quota <= pdf_quota_total);
