-- V99__plan_type_dict_and_group_plan_type.sql
-- 招生类型字典 + 专业组招生类型字段

CREATE TABLE IF NOT EXISTS t_plan_type_dict (
    id                  BIGINT          PRIMARY KEY,
    plan_type           VARCHAR(50)     NOT NULL,
    sort_order          INTEGER         NOT NULL DEFAULT 0,
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_plan_type_dict_plan_type UNIQUE (plan_type)
);

COMMENT ON TABLE t_plan_type_dict IS '招生类型字典表';
COMMENT ON COLUMN t_plan_type_dict.id IS '主键ID(雪花算法)';
COMMENT ON COLUMN t_plan_type_dict.plan_type IS '招生类型(中文，统一命名)';
COMMENT ON COLUMN t_plan_type_dict.sort_order IS '排序权重';
COMMENT ON COLUMN t_plan_type_dict.is_active IS '是否启用';
COMMENT ON COLUMN t_plan_type_dict.created_at IS '创建时间';
COMMENT ON COLUMN t_plan_type_dict.updated_at IS '更新时间';

CREATE INDEX IF NOT EXISTS idx_ptd_active_sort ON t_plan_type_dict (sort_order, id) WHERE is_active = TRUE;

-- 历史专业组不回填，保持 NULL（Admin 显示未分类）；新增/修改/导入时强制校验。
ALTER TABLE t_admission_group ADD COLUMN IF NOT EXISTS plan_type VARCHAR(50);
COMMENT ON COLUMN t_admission_group.plan_type IS '招生类型(中文，来源于 t_plan_type_dict.plan_type；历史数据可为空)';

CREATE INDEX IF NOT EXISTS idx_ag_plan_type ON t_admission_group (plan_type) WHERE is_deleted = FALSE;
