-- ============================================================
-- V91 专业组新增「科类」并纳入业务唯一键
--
-- 背景：专业组查询只按 省份/批次/年份 过滤，3+1+2 省份的物理类考生会看到历史类
--       专业组（反之亦然）。科类按「首选科目」编制，而不是按报考类别：
--       部分省份艺术/体育计划不分首选科目，这类专业组科类填「不分文理」，对所有考生可见；
--       艺体考生兼报普通类时按首选科目匹配，不会被误杀。
--
-- 取值与 t_score_rank / t_batch_score_line.subject_type 保持同一套：
--       物理类 / 历史类 / 文科 / 理科 / 不分文理
--
-- 唯一键必须带科类：同一院校的物理类、历史类专业组可能使用相同组代码，
--       不带科类时导入会把两个组合并，history 也会混在一起。
--
-- ⚠️ 存量数据没有科类，无法可靠回填，本脚本先清空专业组与专业明细。
--    执行后必须在后台「专业组导入」用新模板（新增表头「科类」）重新上传全部批次。
--
-- ⚠️ 与 V87 不同，这里【不】RESTART IDENTITY：
--    用户收藏 t_member_favorite.target_id、志愿快照 t_wish_group_snapshot.group_id
--    都引用专业组 id（无外键）。重置序列后旧 id 会被分配给别的专业组，
--    收藏/志愿会静默指向错误的组；保持序列递增则旧 id 只会变成孤儿，
--    由收藏接口的 invalidIds 与 /group/exists 正常提示清理。
--
-- 外键：t_admission_major_score.group_id -> t_admission_group(id) ON DELETE CASCADE，
--       PG 要求单条语句同时截断两张表（见 V87 说明），不使用 CASCADE。
-- ============================================================

BEGIN;

-- 1. 清空存量数据（不重置自增序列）
TRUNCATE TABLE t_admission_major_score, t_admission_group;

-- 2. 新增科类字段
ALTER TABLE t_admission_group ADD COLUMN subject_type VARCHAR(20) NOT NULL;

ALTER TABLE t_admission_group ADD CONSTRAINT chk_ag_subject_type
    CHECK (subject_type IN ('物理类', '历史类', '文科', '理科', '不分文理'));

COMMENT ON COLUMN t_admission_group.subject_type IS
    '科类：物理类/历史类/文科/理科/不分文理（按首选科目编制；艺体不分首选科目时为不分文理）';

-- 3. 业务唯一键加入科类
ALTER TABLE t_admission_group DROP CONSTRAINT IF EXISTS uk_admission_group;
ALTER TABLE t_admission_group ADD CONSTRAINT uk_admission_group
    UNIQUE (university_id, year, province, batch, subject_type, group_code);

-- 4. 列表排序索引加入科类（app 查询恒带 province + subject_type 等值条件，排序列保持与 ORDER BY 一致）
DROP INDEX IF EXISTS idx_ag_app_list;
CREATE INDEX idx_ag_app_list
    ON t_admission_group (province, subject_type, year DESC, min_rank ASC NULLS LAST, id)
    WHERE is_deleted = FALSE;

-- 5. 同步位次表 / 批次线表的列注释（结构无需修改，导入白名单早已支持不分文理）
COMMENT ON COLUMN t_score_rank.subject_type IS '科类（物理类/历史类/文科/理科/不分文理）';
COMMENT ON COLUMN t_batch_score_line.subject_type IS '科类（物理类/历史类/文科/理科/不分文理）';

ANALYZE t_admission_group;
ANALYZE t_admission_major_score;

COMMIT;
