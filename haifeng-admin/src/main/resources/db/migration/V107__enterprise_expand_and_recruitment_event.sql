-- ============================================================
-- V107 企业管理扩展：企业父子关系 / 工商基础信息 / 岗位职责 / 招聘活动
--
-- 1. t_enterprise：
--    - parent_id：主分公司一对多自关联（主公司 NULL，分公司填主公司 id），
--      供 xlsx 导入按「母公司名称」定位并回填；V15 已保证 enterprise_name NOT NULL UNIQUE。
--      本迁移不新增任何 CHECK 约束，取值限制一律交由业务层处理。
--    - founded_date / leader / credit_code：工商基础信息，均 VARCHAR 展示用。
--    - updated_at 已在 V15 存在（带 trg_enterprise_updated_at 触发器），本迁移不重复添加，
--      C 端仅在 VO 层暴露用于展示「信息更新 YYYY-MM」。
-- 2. t_enterprise_position：新增 job_description（岗位职责描述）。
--    不加 published_at / benefits / salary_note / detail_url：
--    日期复用 updated_at，福利前两项高亮由前端处理，详情页不做直接跳转 apply_link。
-- 3. 新建 t_enterprise_recruitment_event：招聘活动表，与企业一对多。
--    关联岗位以 position_names TEXT[] 存岗位名称文本（不做 id 跳转）；
--    状态不入库，按 start_time / end_time 实时计算，is_closed 供人工关停。
-- ============================================================

BEGIN;

-- ------------------------------------------------------------
-- 1. 企业表扩展
-- ------------------------------------------------------------
ALTER TABLE t_enterprise
    ADD COLUMN IF NOT EXISTS parent_id    BIGINT,
    ADD COLUMN IF NOT EXISTS founded_date VARCHAR(30),
    ADD COLUMN IF NOT EXISTS leader       VARCHAR(50),
    ADD COLUMN IF NOT EXISTS credit_code  VARCHAR(32);

COMMENT ON COLUMN t_enterprise.parent_id    IS '上级企业ID(逻辑外键，主公司为NULL)';
COMMENT ON COLUMN t_enterprise.founded_date IS '成立日期';
COMMENT ON COLUMN t_enterprise.leader       IS '负责人';
COMMENT ON COLUMN t_enterprise.credit_code  IS '统一社会信用代码';

CREATE INDEX IF NOT EXISTS idx_ent_parent
    ON t_enterprise(parent_id) WHERE is_deleted = FALSE;

-- ------------------------------------------------------------
-- 2. 企业岗位表扩展
-- ------------------------------------------------------------
ALTER TABLE t_enterprise_position
    ADD COLUMN IF NOT EXISTS job_description TEXT;

COMMENT ON COLUMN t_enterprise_position.job_description IS '岗位职责描述';

-- ------------------------------------------------------------
-- 3. 招聘活动表（企业一对多）
-- ------------------------------------------------------------
-- 数据库不做任何取值/枚举/长度限制，业务口径由导入与前端校验承担
CREATE TABLE IF NOT EXISTS t_enterprise_recruitment_event (
    id                  BIGINT          PRIMARY KEY,
    enterprise_id       BIGINT          NOT NULL,
    title               TEXT,
    type                TEXT,
    tags                TEXT[]          NOT NULL DEFAULT '{}',
    start_time          TIMESTAMPTZ,
    end_time            TIMESTAMPTZ,
    school              TEXT,
    venue               TEXT,
    target_majors       TEXT[]          NOT NULL DEFAULT '{}',
    position_names      TEXT[]          NOT NULL DEFAULT '{}',
    is_closed           BOOLEAN         NOT NULL DEFAULT FALSE,
    is_deleted          BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE t_enterprise_recruitment_event IS '企业招聘活动表';
COMMENT ON COLUMN t_enterprise_recruitment_event.id              IS '主键ID(雪花算法)';
COMMENT ON COLUMN t_enterprise_recruitment_event.enterprise_id   IS '企业ID(逻辑外键)';
COMMENT ON COLUMN t_enterprise_recruitment_event.title           IS '活动名称';
COMMENT ON COLUMN t_enterprise_recruitment_event.type            IS '活动类型(自由文本，不做枚举限制)';
COMMENT ON COLUMN t_enterprise_recruitment_event.tags            IS '活动标签数组(如: 线下/2027届)';
COMMENT ON COLUMN t_enterprise_recruitment_event.start_time      IS '开始时间';
COMMENT ON COLUMN t_enterprise_recruitment_event.end_time        IS '结束时间';
COMMENT ON COLUMN t_enterprise_recruitment_event.school          IS '学校';
COMMENT ON COLUMN t_enterprise_recruitment_event.venue           IS '地点';
COMMENT ON COLUMN t_enterprise_recruitment_event.target_majors   IS '面向专业数组';
COMMENT ON COLUMN t_enterprise_recruitment_event.position_names  IS '关联岗位名称数组(文本展示，不做id跳转)';
COMMENT ON COLUMN t_enterprise_recruitment_event.is_closed       IS '是否人工关停';
COMMENT ON COLUMN t_enterprise_recruitment_event.is_deleted      IS '是否删除';
COMMENT ON COLUMN t_enterprise_recruitment_event.created_at      IS '创建时间';
COMMENT ON COLUMN t_enterprise_recruitment_event.updated_at      IS '更新时间';

CREATE INDEX IF NOT EXISTS idx_ere_enterprise
    ON t_enterprise_recruitment_event(enterprise_id) WHERE is_deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_ere_start_time
    ON t_enterprise_recruitment_event(start_time) WHERE is_deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_ere_tags
    ON t_enterprise_recruitment_event USING GIN (tags) WHERE is_deleted = FALSE;

DROP TRIGGER IF EXISTS trg_enterprise_recruitment_event_updated_at ON t_enterprise_recruitment_event;
CREATE TRIGGER trg_enterprise_recruitment_event_updated_at
    BEFORE UPDATE ON t_enterprise_recruitment_event
    FOR EACH ROW EXECUTE FUNCTION fn_update_timestamp();

-- ------------------------------------------------------------
-- 4. 模块菜单声明 + 默认超级管理员授权
--    parent_id = 2074728249027596349（企业管理顶级模块）
-- ------------------------------------------------------------
INSERT INTO sys_module (id, module_name, module_code, parent_id, level, path, sort_order)
VALUES (2074728249900000107, '招聘活动管理', 'company_event', 2074728249027596349, 2, '/company/event', 3)
ON CONFLICT (module_code) DO NOTHING;

INSERT INTO sys_role_module (id, role_id, module_id)
SELECT 2074728249900000108, r.id, m.id
FROM sys_role r
JOIN sys_module m ON m.module_code = 'company_event'
WHERE r.role_code = 'super_admin'
ON CONFLICT (role_id, module_id) DO NOTHING;

COMMIT;
