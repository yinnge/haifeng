-- V103__create_teacher_student_and_wish_plan_student.sql
-- 教师代填志愿：学生管理表 + 志愿表学生归属列
--
-- 一、t_teacher_student：教师「学生管理表」
--   1. 结构完全镜像 t_member_gaokao（含 V45/V52/V53/V95/V102 后续字段与 CHECK 约束），
--      用 LIKE ... INCLUDING ALL 复制，保证档案列口径与普通会员 100% 一致，避免手写漏列；
--   2. 学生「不是真实用户」，故去掉 member_id，改为 teacher_id（归属教师）+ name（学生姓名）；
--   3. 学生由教师物理删除（无 is_deleted 逻辑删除列），删除时连带清空其志愿表。
--
-- 二、t_wish_plan 加 student_id：
--   学生方案 member_id = 教师本人、student_id = 学生 id（复用现有 member_id 所有权校验，
--   教师天然是 plan 所有者，改动最小）；普通会员 student_id 恒为 NULL。

BEGIN;

-- ==================== 一、学生管理表 ====================

CREATE TABLE IF NOT EXISTS t_teacher_student (LIKE t_member_gaokao INCLUDING ALL);

-- 去掉 member_id（学生不关联会员），换成教师归属 + 学生姓名
ALTER TABLE t_teacher_student DROP COLUMN IF EXISTS member_id;
ALTER TABLE t_teacher_student
    ADD COLUMN IF NOT EXISTS teacher_id BIGINT       NOT NULL,
    ADD COLUMN IF NOT EXISTS name       VARCHAR(50)  NOT NULL;

-- LIKE 不复制触发器，故为 t_teacher_student 单独建 updated_at 触发器（与原表语义一致）
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_trigger
        WHERE tgname = 'trg_ts_updated_at'
          AND tgrelid = 't_teacher_student'::regclass
    ) THEN
        CREATE TRIGGER trg_ts_updated_at
            BEFORE UPDATE ON t_teacher_student
            FOR EACH ROW EXECUTE FUNCTION fn_update_timestamp();
    END IF;
END
$$;

-- 索引：教师查自己的学生列表（列表按 teacher_id 过滤）
CREATE INDEX IF NOT EXISTS idx_ts_teacher ON t_teacher_student (teacher_id);
CREATE INDEX IF NOT EXISTS idx_ts_province_year ON t_teacher_student (gaokao_province, gaokao_year);

-- 外键：学生归属教师（仅当不存在时添加）
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_ts_teacher'
          AND conrelid = 't_teacher_student'::regclass
    ) THEN
        ALTER TABLE t_teacher_student
            ADD CONSTRAINT fk_ts_teacher
            FOREIGN KEY (teacher_id) REFERENCES t_member(id);
    END IF;
END
$$;

-- 注释
COMMENT ON TABLE  t_teacher_student IS '教师学生管理表：教师一对多学生，学生非真实会员，档案字段镜像 t_member_gaokao';
COMMENT ON COLUMN t_teacher_student.id IS '主键ID（雪花算法）';
COMMENT ON COLUMN t_teacher_student.teacher_id IS '归属教师会员ID（t_member.id）';
COMMENT ON COLUMN t_teacher_student.name IS '学生姓名';

-- ==================== 二、志愿表加学生归属列 ====================

ALTER TABLE t_wish_plan
    ADD COLUMN IF NOT EXISTS student_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_wp_student ON t_wish_plan (student_id) WHERE student_id IS NOT NULL AND is_deleted = FALSE;

COMMENT ON COLUMN t_wish_plan.student_id IS '学生ID（教师代填时关联 t_teacher_student.id；普通会员方案为 NULL）';

COMMIT;
