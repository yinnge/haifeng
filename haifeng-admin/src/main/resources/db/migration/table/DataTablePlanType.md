# 招生类型相关表结构调整（V99-V101）

## 1. 招生类型字典 `t_plan_type_dict`（V99）

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| id | BIGINT | PRIMARY KEY | 雪花 ID |
| plan_type | VARCHAR(50) | NOT NULL, UNIQUE | 招生类型中文统一命名 |
| sort_order | INTEGER | NOT NULL DEFAULT 0 | 排序权重 |
| is_active | BOOLEAN | NOT NULL DEFAULT TRUE | 是否启用 |
| created_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | 创建时间 |
| updated_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | 更新时间 |

不预置初始数据；被未删除专业组引用时禁止改名、停用、删除。

## 2. 专业组 `t_admission_group`（V99）

- 新增 `plan_type VARCHAR(50) NULL`：招生类型中文值（来源于 `t_plan_type_dict.plan_type`）。
- 历史数据不回填，保持 NULL；新增/修改/导入强制必填并校验启用字典值。
- 新增部分索引 `idx_ag_plan_type (plan_type) WHERE is_deleted = FALSE`。
- 原业务唯一键不变，`plan_type` 不进入唯一键。

## 3. 志愿专业组快照 `t_wish_group_snapshot`（V100）

- 新增 `plan_type VARCHAR(50) NULL`。
- 旧志愿主表、专业组快照、专业快照及 PDF 报告历史数据全部清理，不做回填。

## 4. 特殊通道与强基计划（V101）

- `t_special_channel` 删除 `channel_name IN ('民族班', '统招')` 的记录，并先删除 `t_special_channel_university` 中对应通道关联。
- `t_special_channel_university` 删除 `year IS NULL` 的旧记录后，将 `year` 设为 `NOT NULL`。
- `t_strong_base_score.subject_type` 的 `综合改革` 统一更新为 `不分文理`；若存在唯一键冲突则中止迁移，需人工处理后重试。
- `t_strong_base_score.subject_type` 注释更新为：物理类/历史类/理科/文科/不分文理。
