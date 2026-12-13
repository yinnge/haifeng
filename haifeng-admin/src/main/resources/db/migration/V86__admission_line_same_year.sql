-- ============================================================
-- V86: 线差同年归一 + 数据质量收缩上限
--
-- 背景（2024/2025 山西数据离线回测，docs/backtest/report.md）：
--   1. 若"历史年份的校线"统一减去"用户档案里那条线（通常是上一年）"，
--      则历史侧与用户侧的年份口径不一致，批次线年际漂移会按方向
--      系统性地把结果推向"偏保"或"偏冲"。改为：历史年份用该年自己的批次线，
--      缺当年线时在 [年份-5, 年份] 内回退最近年份，并按距离给权重打折。
--      年份与折扣只在服务端内部生效，不对前端暴露。
--   2. 原数据质量修正把「年份数 ×0.60」与「新旧高考 ×0.75」连乘，
--      在只有 1 年历史时 qualityMod≈0.45（向 0.5 拉 55%），
--      档位只能落在 冲/稳，"保/垫"结构性不可达（回测档位分布：冲 39.7% / 稳 60.3%）。
--      取消新旧高考连乘 + 给收缩幅度设上限后：冲 29.2% / 稳 25.2% / 保 35.0%，
--      Brier 0.168→0.143（历史）、0.155→0.123（物理）。
--
-- 本迁移只加参数，不改任何现有配置权重（权重建议保留 线差0.42/位次0.50：
-- 回测显示下调位次权重会使 AUC/Brier 变差）。
-- ============================================================

ALTER TABLE gaokao_config
    ADD COLUMN IF NOT EXISTS quality_pull_cap       NUMERIC(3,2) DEFAULT 0.35,
    ADD COLUMN IF NOT EXISTS line_staleness_decay   NUMERIC(4,2) DEFAULT 0.85,
    ADD COLUMN IF NOT EXISTS line_staleness_floor   NUMERIC(3,2) DEFAULT 0.60;

COMMENT ON COLUMN gaokao_config.quality_pull_cap IS
    '数据质量收缩幅度上限（0~0.9），默认 0.35：把结果拉向 0.5 的最大比例，避免薄数据把结果压平';
COMMENT ON COLUMN gaokao_config.line_staleness_decay IS
    '批次线陈旧衰减系数（默认 0.85）：历史年份取不到当年线时，每远 1 年的权重乘一次';
COMMENT ON COLUMN gaokao_config.line_staleness_floor IS
    '批次线陈旧衰减下限（默认 0.60）：衰减后的最低权重系数';

UPDATE gaokao_config
SET quality_pull_cap     = COALESCE(quality_pull_cap, 0.35),
    line_staleness_decay = COALESCE(line_staleness_decay, 0.85),
    line_staleness_floor = COALESCE(line_staleness_floor, 0.60)
WHERE quality_pull_cap IS NULL
   OR line_staleness_decay IS NULL
   OR line_staleness_floor IS NULL;
