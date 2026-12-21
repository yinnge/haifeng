-- ============================================================
-- V96 批次字典 + 分数线表
--
-- 背景：不同批次使用的资格线类型不同（如提前批A段使用特控线，普通本科批使用本科线），
--       原 t_batch_score_line 把批次名称和分数线混在一张表、批次名称是自由文本。
-- 方案：
--   1. t_batch：批次字典，记录批次及其资格线类型（eligibility_line_type）
--   2. t_score_line：分数线表，按省份/年份/科类/分数线类型维护分数
--   3. 直接下线旧的 t_batch_score_line（当前无用户数据，不迁移）
-- 口径：
--   province 存中文省名；subject_type 沿用物理类/历史类/文科/理科/不分文理
-- ============================================================

BEGIN;

-- ===========================================================
-- 1. t_batch（批次字典）
-- ===========================================================
CREATE TABLE IF NOT EXISTS t_batch (
    id                      BIGINT          PRIMARY KEY,
    province                VARCHAR(20)     NOT NULL,
    year                    SMALLINT        NOT NULL,
    batch_code              VARCHAR(30)     NOT NULL,
    stage                   VARCHAR(10),
    batch_name              VARCHAR(50)     NOT NULL,
    volunteer_mode          VARCHAR(20)     NOT NULL,
    group_count             SMALLINT,
    eligibility_line_type   VARCHAR(30)     NOT NULL,
    sort_no                 SMALLINT,
    is_deleted              BOOLEAN         NOT NULL DEFAULT FALSE,
    version                 INTEGER         NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_batch
    ON t_batch (province, year, batch_code, COALESCE(stage, ''))
    WHERE is_deleted = FALSE;

CREATE INDEX IF NOT EXISTS idx_batch_lookup
    ON t_batch (province, year)
    WHERE is_deleted = FALSE;

COMMENT ON TABLE t_batch IS '高考批次字典表：记录各省各年份批次及其使用的资格线类型';
COMMENT ON COLUMN t_batch.id IS '主键ID（雪花算法）';
COMMENT ON COLUMN t_batch.province IS '省份名称';
COMMENT ON COLUMN t_batch.year IS '年份';
COMMENT ON COLUMN t_batch.batch_code IS '批次编码（如 BENKE_TIQIAN / BENKE，可扩展）';
COMMENT ON COLUMN t_batch.stage IS '提前批分段（如 A/B/C，可为空）';
COMMENT ON COLUMN t_batch.batch_name IS '批次名称';
COMMENT ON COLUMN t_batch.volunteer_mode IS '志愿模式：PARALLEL / SEQUENTIAL / SINGLE';
COMMENT ON COLUMN t_batch.group_count IS '志愿/专业组数量';
COMMENT ON COLUMN t_batch.eligibility_line_type IS '该批次资格线类型（关联 t_score_line.line_type）';
COMMENT ON COLUMN t_batch.sort_no IS '排序值';
COMMENT ON COLUMN t_batch.is_deleted IS '软删除标记';
COMMENT ON COLUMN t_batch.version IS '乐观锁版本号';
COMMENT ON COLUMN t_batch.created_at IS '创建时间';
COMMENT ON COLUMN t_batch.updated_at IS '更新时间';

-- ===========================================================
-- 2. t_score_line（分数线表）
-- ===========================================================
CREATE TABLE IF NOT EXISTS t_score_line (
    id                      BIGINT          PRIMARY KEY,
    province                VARCHAR(20)     NOT NULL,
    year                    SMALLINT        NOT NULL,
    subject_type            VARCHAR(20)     NOT NULL,
    line_type               VARCHAR(30)     NOT NULL,
    score                   INTEGER         NOT NULL,
    rank_line               INTEGER,
    caliber                 VARCHAR(20),
    is_deleted              BOOLEAN         NOT NULL DEFAULT FALSE,
    version                 INTEGER         NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_score_line
    ON t_score_line (province, year, subject_type, line_type)
    WHERE is_deleted = FALSE;

CREATE INDEX IF NOT EXISTS idx_score_line_lookup
    ON t_score_line (province, year, subject_type)
    WHERE is_deleted = FALSE;

COMMENT ON TABLE t_score_line IS '高考分数线表：记录各省各年份各科类各分数线类型的分数';
COMMENT ON COLUMN t_score_line.id IS '主键ID（雪花算法）';
COMMENT ON COLUMN t_score_line.province IS '省份名称';
COMMENT ON COLUMN t_score_line.year IS '年份';
COMMENT ON COLUMN t_score_line.subject_type IS '科类（物理类/历史类/文科/理科/不分文理）';
COMMENT ON COLUMN t_score_line.line_type IS '分数线类型（本科线/特控线/专科线等）';
COMMENT ON COLUMN t_score_line.score IS '分数线';
COMMENT ON COLUMN t_score_line.rank_line IS '分数线对应位次';
COMMENT ON COLUMN t_score_line.caliber IS '分数线口径';
COMMENT ON COLUMN t_score_line.is_deleted IS '软删除标记';
COMMENT ON COLUMN t_score_line.version IS '乐观锁版本号';
COMMENT ON COLUMN t_score_line.created_at IS '创建时间';
COMMENT ON COLUMN t_score_line.updated_at IS '更新时间';

-- ===========================================================
-- 3. 下线旧批次分数线表
-- ===========================================================
DROP TABLE IF EXISTS t_batch_score_line;

-- ===========================================================
-- 4. 菜单权限：替换旧的「批次基线管理」为「批次字典管理」「分数线管理」
-- ===========================================================
INSERT INTO sys_module (id, module_name, module_code, parent_id, level, path, sort_order)
VALUES
    (2074728249900000001, '批次字典管理', 'algo_score_batch', 2074728249027596324, 3, '/algorithm/score/batch', 2),
    (2074728249900000002, '分数线管理', 'algo_score_line', 2074728249027596324, 3, '/algorithm/score/line', 3)
ON CONFLICT (module_code) DO NOTHING;

UPDATE sys_module SET sort_order = 4 WHERE module_code = 'algo_score_prov';

-- 原拥有「批次基线管理」权限的角色同步授予两个新模块
-- 注意：旧 role_module 行此时尚未删除，新行 ID 不能复用 rm.id，偏移生成避免主键冲突
INSERT INTO sys_role_module (id, role_id, module_id)
SELECT rm.id + 1000000000000000, rm.role_id, m.id
FROM sys_role_module rm
JOIN sys_module old_m ON old_m.id = rm.module_id AND old_m.module_code = 'algo_score_baseline'
JOIN sys_module m ON m.module_code = 'algo_score_batch'
ON CONFLICT (role_id, module_id) DO NOTHING;

INSERT INTO sys_role_module (id, role_id, module_id)
SELECT rm.id + 2000000000000000, rm.role_id, m.id
FROM sys_role_module rm
JOIN sys_module old_m ON old_m.id = rm.module_id AND old_m.module_code = 'algo_score_baseline'
JOIN sys_module m ON m.module_code = 'algo_score_line'
ON CONFLICT (role_id, module_id) DO NOTHING;

DELETE FROM sys_role_module
WHERE module_id IN (SELECT id FROM sys_module WHERE module_code = 'algo_score_baseline');

DELETE FROM sys_module WHERE module_code = 'algo_score_baseline';

COMMIT;
