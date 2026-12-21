-- ============================================================
-- V95 省份改革配置补充：满分 / 单科标准分 / 选考科目池；高考档案新增「技术」单科成绩
--
-- 1. total_score：高考总分满分。海南 900（标准分）、上海 660、其余 750。
--    只用于输入校验与前端输入上限，不参与安全系数计算
--    （安全系数的线差比、位次比、波动率都是同省同口径相除，与满分无关）。
-- 2. score_standardized：单科成绩是否为标准分。海南单科标准分 Ti = 180 + 30×Zi，区间 [60, 300]，
--    不是原始分，因此无法做「数学 ≥ 120」这类单科判断：标准分省份的单科成绩约束一律不触发。
-- 3. subject_pool：3+3 选考科目池。NULL = 默认六科（物理/化学/生物/政治/历史/地理）；
--    浙江为 7 选 3，多一门「技术」。3+1+2 的首选/再选科目全国统一，不读此字段。
-- ============================================================

BEGIN;

ALTER TABLE t_province_reform
    ADD COLUMN IF NOT EXISTS total_score        SMALLINT NOT NULL DEFAULT 750,
    ADD COLUMN IF NOT EXISTS score_standardized BOOLEAN  NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS subject_pool       TEXT[];

ALTER TABLE t_province_reform ADD CONSTRAINT chk_pr_total_score
    CHECK (total_score BETWEEN 100 AND 1000);

ALTER TABLE t_province_reform ADD CONSTRAINT chk_pr_subject_pool
    CHECK (subject_pool IS NULL
        OR (cardinality(subject_pool) >= 3
            AND subject_pool <@ ARRAY['物理','化学','生物','政治','历史','地理','技术']::TEXT[]));

COMMENT ON COLUMN t_province_reform.total_score IS
    '高考总分满分（海南900标准分/上海660/其余750），仅用于输入校验，不参与安全系数计算';
COMMENT ON COLUMN t_province_reform.score_standardized IS
    '单科成绩是否为标准分（海南：单科[60,300]），为真时单科成绩约束不触发';
COMMENT ON COLUMN t_province_reform.subject_pool IS
    '3+3 选考科目池，NULL=默认六科；浙江为7选3（含技术）';

UPDATE t_province_reform SET total_score = 900, score_standardized = TRUE WHERE province = '海南';
UPDATE t_province_reform SET total_score = 660 WHERE province = '上海';
UPDATE t_province_reform SET subject_pool = '{物理,化学,生物,政治,历史,地理,技术}' WHERE province = '浙江';

-- 高考档案：浙江选考「技术」的单科成绩
ALTER TABLE t_member_gaokao ADD COLUMN IF NOT EXISTS score_technology INTEGER;
COMMENT ON COLUMN t_member_gaokao.score_technology IS '技术分数（浙江 7 选 3）';

COMMIT;
