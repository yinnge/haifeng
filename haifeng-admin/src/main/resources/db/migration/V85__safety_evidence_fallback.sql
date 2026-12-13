-- ============================================================
-- V85: 安全系数"数据不足"兜底参数
--
-- 背景：历史录取数据存在大量空值（中位位次缺失约 63%，部分年份整行为空），
--       原实现把"没有证据"当成中性分 0.5 输出，恰好落在"稳"档，等于对外给了
--       一个没有任何数据支撑的确定性结论。
--       本次新增三个可配置参数，让"缺失"体现为覆盖率下降 + 向中性值收缩，
--       必要时由代码显式返回"数据不足"等级。
--
-- 参数说明：
--   avg_rank_fallback_factor  中位位次缺失时的估算系数（实测 avgRank/minRank
--                             中位数为 0.951，原硬编码 0.85 会把学校系统性看难）
--   min_evidence_coverage     证据覆盖率低于该值即判为"数据不足"（0~1）
--   completeness_floor        数据质量修正的完整度下限系数（0~1），
--                             完整度越低越向 0.5 收缩
-- ============================================================

ALTER TABLE gaokao_config
    ADD COLUMN IF NOT EXISTS avg_rank_fallback_factor NUMERIC(4,3) DEFAULT 0.950,
    ADD COLUMN IF NOT EXISTS min_evidence_coverage    NUMERIC(3,2) DEFAULT 0.30,
    ADD COLUMN IF NOT EXISTS completeness_floor       NUMERIC(3,2) DEFAULT 0.55;

COMMENT ON COLUMN gaokao_config.avg_rank_fallback_factor IS
    '中位位次缺失时的估算系数（0.5~1.0），默认 0.95；仅在中位位次与最高位次都缺失时生效';
COMMENT ON COLUMN gaokao_config.min_evidence_coverage IS
    '证据覆盖率下限（0~1），低于该值返回"数据不足"，不再输出具体等级，默认 0.30';
COMMENT ON COLUMN gaokao_config.completeness_floor IS
    '数据质量修正的完整度下限（0~1），默认 0.55：完整度为 0 时质量修正乘以该系数';

-- 兜底：老数据新增列后如为 NULL（例如历史手工插入的行），补齐为默认值
UPDATE gaokao_config
SET avg_rank_fallback_factor = COALESCE(avg_rank_fallback_factor, 0.950),
    min_evidence_coverage    = COALESCE(min_evidence_coverage, 0.30),
    completeness_floor       = COALESCE(completeness_floor, 0.55)
WHERE avg_rank_fallback_factor IS NULL
   OR min_evidence_coverage IS NULL
   OR completeness_floor IS NULL;
