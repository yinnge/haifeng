-- 专业组与学科评估筛选共用的业务配置；单例主键不走雪花或自增。
CREATE TABLE t_admission_group_config (
    id               BIGINT      PRIMARY KEY,
    unified_year     SMALLINT    NOT NULL,
    evaluation_round VARCHAR(20) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_admission_group_config_singleton CHECK (id = 1),
    CONSTRAINT chk_admission_group_config_year CHECK (unified_year BETWEEN 2000 AND 2100),
    CONSTRAINT chk_admission_group_config_round CHECK (evaluation_round ~ '[^[:space:]]')
);

COMMENT ON TABLE t_admission_group_config IS '专业组业务配置（单例，仅 id=1）';
COMMENT ON COLUMN t_admission_group_config.unified_year IS '专业组统一年份';
COMMENT ON COLUMN t_admission_group_config.evaluation_round IS '专业组筛选使用的学科评估轮次，与学科评估数据的轮次原值匹配';

CREATE TRIGGER trg_admission_group_config_updated_at
    BEFORE UPDATE ON t_admission_group_config
    FOR EACH ROW EXECUTE FUNCTION fn_update_timestamp();

INSERT INTO t_admission_group_config (id, unified_year, evaluation_round)
VALUES (1, 2026, '第四轮');

CREATE INDEX idx_se_published_round_grade_university
    ON t_subject_evaluation (evaluation_round, evaluation_grade, university_id)
    WHERE status = 1;
