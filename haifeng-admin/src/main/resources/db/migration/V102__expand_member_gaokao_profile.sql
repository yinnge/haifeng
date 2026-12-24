-- ============================================================
-- V102 高考档案字段扩充：专项/身份/身体/体能/AI 画像 + 存量字段类型与口径修正
--
-- 1. score_english -> score_foreign_language：外语语种可能是日语等非英语，字段名纠正
-- 2. tuition_affordability VARCHAR(50) -> SMALLINT（元/年）：支持 >= 数值比较
-- 3. political_review_status VARCHAR(200) -> VARCHAR(20)：收敛为受控枚举
-- 4. 新增 25 项字段（P0 专项/政策加分、P1 身体与体能、P2 类型语义、AI 画像）
-- 5. 枚举与代码字段统一以 CHECK 约束兜底，Java 侧同步枚举常量校验
-- 6. gaokao_province 保持裸省份名口径不变，本次不做省份代码改造
-- ============================================================

BEGIN;

-- ==================== 一、存量字段改名与清洗 ====================

ALTER TABLE t_member_gaokao
    RENAME COLUMN score_english TO score_foreign_language;

UPDATE t_constraint_dict
   SET check_field = 'score_foreign_language'
 WHERE check_field = 'score_english';

UPDATE t_constraint_dict
   SET extra_field = 'score_foreign_language'
 WHERE extra_field = 'score_english';

-- 学费承受度：提取文本中的数字（带「万」×10000），无法解析置 NULL，上限 500000 元/年
ALTER TABLE t_member_gaokao
    ALTER COLUMN tuition_affordability TYPE SMALLINT
    USING (
        CASE
            WHEN tuition_affordability ~ '([0-9]+(\.[0-9]+)?)[ ]*万'
                THEN LEAST(500000, ROUND(
                    substring(tuition_affordability from '([0-9]+(\.[0-9]+)?)')::numeric * 10000
                ))::SMALLINT
            WHEN tuition_affordability ~ '[0-9]+(\.[0-9]+)?'
                THEN LEAST(500000, ROUND(
                    substring(tuition_affordability from '([0-9]+(\.[0-9]+)?)')::numeric
                ))::SMALLINT
            ELSE NULL
        END
    );

-- 政审情况：先判「不合格」（包含「合格」子串），再判「合格」，其余无法映射置 NULL
ALTER TABLE t_member_gaokao
    ALTER COLUMN political_review_status TYPE VARCHAR(20)
    USING (
        CASE
            WHEN political_review_status LIKE '%未政审%' THEN '未政审'
            WHEN political_review_status LIKE '%不合格%' THEN '不合格'
            WHEN political_review_status LIKE '%合格%' THEN '合格'
            ELSE NULL
        END
    );

-- 政治面貌 / 户籍类型：兼容旧枚举值，统一到受控取值；空串/空白归一化为 NULL（存量表单可能落 ''，CHECK 不接受空串）
UPDATE t_member_gaokao
   SET political_status = CASE NULLIF(BTRIM(political_status), '')
           WHEN '中共党员' THEN '党员'
           WHEN '中共预备党员' THEN '预备党员'
           WHEN '共青团员' THEN '团员'
           ELSE NULLIF(BTRIM(political_status), '')
       END,
       household_type = CASE NULLIF(BTRIM(household_type), '')
           WHEN '城镇' THEN '城镇户籍'
           WHEN '农村' THEN '农村户籍'
           ELSE NULLIF(BTRIM(household_type), '')
       END
 WHERE political_status IS DISTINCT FROM NULLIF(BTRIM(political_status), '')
    OR household_type IS DISTINCT FROM NULLIF(BTRIM(household_type), '')
    OR political_status IN ('中共党员', '中共预备党员', '共青团员')
    OR household_type IN ('城镇', '农村');

-- ==================== 二、新增字段 ====================

ALTER TABLE t_member_gaokao
    ADD COLUMN IF NOT EXISTS ethnicity                    VARCHAR(10),
    ADD COLUMN IF NOT EXISTS vision_type                  VARCHAR(10),
    ADD COLUMN IF NOT EXISTS policy_bonus                 SMALLINT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS oral_exam_level              VARCHAR(10),
    ADD COLUMN IF NOT EXISTS household_county_code        VARCHAR(20),
    ADD COLUMN IF NOT EXISTS school_county_code           VARCHAR(20),
    ADD COLUMN IF NOT EXISTS local_study_years            SMALLINT,
    ADD COLUMN IF NOT EXISTS guardian_household_same      BOOLEAN,
    ADD COLUMN IF NOT EXISTS special_plan_signup_status   VARCHAR(20),
    ADD COLUMN IF NOT EXISTS hearing                      VARCHAR(20),
    ADD COLUMN IF NOT EXISTS is_single_color_recognizable BOOLEAN,
    ADD COLUMN IF NOT EXISTS infectious_disease           VARCHAR(20),
    ADD COLUMN IF NOT EXISTS birth_date                   DATE,
    ADD COLUMN IF NOT EXISTS marital_status               VARCHAR(10),
    ADD COLUMN IF NOT EXISTS fitness_50m                  NUMERIC(5,1),
    ADD COLUMN IF NOT EXISTS fitness_long_jump            NUMERIC(5,1),
    ADD COLUMN IF NOT EXISTS fitness_1000m                NUMERIC(5,1),
    ADD COLUMN IF NOT EXISTS fitness_pullup               SMALLINT,
    ADD COLUMN IF NOT EXISTS rank_source                  VARCHAR(20),
    ADD COLUMN IF NOT EXISTS intended_major               VARCHAR(200),
    ADD COLUMN IF NOT EXISTS target_city                  VARCHAR(100),
    ADD COLUMN IF NOT EXISTS budget_total                 INTEGER,
    ADD COLUMN IF NOT EXISTS accept_abroad                BOOLEAN;

-- ==================== 三、CHECK 约束（幂等） ====================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_ethnicity' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_ethnicity
            CHECK (ethnicity IS NULL OR ethnicity ~ '^[0-9]{2}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_vision_type' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_vision_type
            CHECK (vision_type IS NULL OR vision_type IN ('裸眼', '矫正'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_policy_bonus' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_policy_bonus
            CHECK (policy_bonus BETWEEN 0 AND 50);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_oral_exam_level' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_oral_exam_level
            CHECK (oral_exam_level IS NULL OR oral_exam_level IN ('优', '良', '合格', '不合格', '未考'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_household_county_code' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_household_county_code
            CHECK (household_county_code IS NULL OR household_county_code ~ '^[0-9]{6}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_school_county_code' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_school_county_code
            CHECK (school_county_code IS NULL OR school_county_code ~ '^[0-9]{6}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_local_study_years' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_local_study_years
            CHECK (local_study_years IS NULL OR local_study_years BETWEEN 0 AND 12);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_special_plan_signup_status' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_special_plan_signup_status
            CHECK (special_plan_signup_status IS NULL OR special_plan_signup_status IN ('未报名', '待审核', '通过', '不通过'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_hearing' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_hearing
            CHECK (hearing IS NULL OR hearing IN ('正常', '听力异常', '听力障碍'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_infectious_disease' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_infectious_disease
            CHECK (infectious_disease IS NULL OR infectious_disease IN ('无', '乙肝', '结核', '其他'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_marital_status' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_marital_status
            CHECK (marital_status IS NULL OR marital_status IN ('未婚', '已婚'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_fitness_50m' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_fitness_50m
            CHECK (fitness_50m IS NULL OR (fitness_50m >= 0 AND fitness_50m <= 60));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_fitness_long_jump' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_fitness_long_jump
            CHECK (fitness_long_jump IS NULL OR (fitness_long_jump >= 0 AND fitness_long_jump <= 400));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_fitness_1000m' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_fitness_1000m
            CHECK (fitness_1000m IS NULL OR (fitness_1000m >= 0 AND fitness_1000m <= 600));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_fitness_pullup' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_fitness_pullup
            CHECK (fitness_pullup IS NULL OR (fitness_pullup >= 0 AND fitness_pullup <= 100));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_rank_source' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_rank_source
            CHECK (rank_source IS NULL OR rank_source IN ('系统查询', '用户自定义'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_tuition_affordability' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_tuition_affordability
            CHECK (tuition_affordability IS NULL OR tuition_affordability BETWEEN 0 AND 500000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_budget_total' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_budget_total
            CHECK (budget_total IS NULL OR budget_total BETWEEN 0 AND 2000000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_political_review_status' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_political_review_status
            CHECK (political_review_status IS NULL OR political_review_status IN ('合格', '不合格', '未政审'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_political_status' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_political_status
            CHECK (political_status IS NULL OR political_status IN ('党员', '预备党员', '团员', '群众'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_mg_household_type' AND conrelid = 't_member_gaokao'::regclass) THEN
        ALTER TABLE t_member_gaokao ADD CONSTRAINT chk_mg_household_type
            CHECK (household_type IS NULL OR household_type IN ('农村户籍', '城镇户籍'));
    END IF;
END
$$;

-- ==================== 四、字段注释 ====================

COMMENT ON COLUMN t_member_gaokao.score IS '高考文化总分（不含政策性照顾加分；投档总分 = score + policy_bonus）';
COMMENT ON COLUMN t_member_gaokao.rank IS '位次（系统查询或用户自定义，由 rank_source 区分）';
COMMENT ON COLUMN t_member_gaokao.score_foreign_language IS '外语成绩（日语等小语种同样存此列）';
COMMENT ON COLUMN t_member_gaokao.policy_bonus IS '政策性照顾加分（默认0；一分一段表与线差均按含加分总分口径）';
COMMENT ON COLUMN t_member_gaokao.ethnicity IS '民族代码（GB 3304 两位数字，如 01 汉族）';
COMMENT ON COLUMN t_member_gaokao.vision_type IS '视力类型（裸眼/矫正；军校要求裸眼，临床医学接受矫正）';
COMMENT ON COLUMN t_member_gaokao.oral_exam_level IS '外语口试等级（优/良/合格/不合格/未考）';
COMMENT ON COLUMN t_member_gaokao.household_county_code IS '户籍县行政区划代码（GB/T 2260 六位）';
COMMENT ON COLUMN t_member_gaokao.school_county_code IS '学籍县行政区划代码（GB/T 2260 六位）';
COMMENT ON COLUMN t_member_gaokao.local_study_years IS '本地实际就读年限（专项计划一般要求满3年）';
COMMENT ON COLUMN t_member_gaokao.guardian_household_same IS '父亲/母亲或法定监护人户籍是否与考生同县';
COMMENT ON COLUMN t_member_gaokao.special_plan_signup_status IS '高校专项报名审核状态（未报名/待审核/通过/不通过）';
COMMENT ON COLUMN t_member_gaokao.hearing IS '听力状况（正常/听力异常/听力障碍）';
COMMENT ON COLUMN t_member_gaokao.is_single_color_recognizable IS '能否准确识别红黄绿蓝紫任一颜色';
COMMENT ON COLUMN t_member_gaokao.infectious_disease IS '传染病（无/乙肝/结核/其他）';
COMMENT ON COLUMN t_member_gaokao.birth_date IS '出生日期（军校/公安年龄限制）';
COMMENT ON COLUMN t_member_gaokao.marital_status IS '婚姻状况（部分军校限未婚）';
COMMENT ON COLUMN t_member_gaokao.fitness_50m IS '50米跑成绩（秒，公安司法体能测评）';
COMMENT ON COLUMN t_member_gaokao.fitness_long_jump IS '立定跳远成绩（厘米，公安司法体能测评）';
COMMENT ON COLUMN t_member_gaokao.fitness_1000m IS '1000米跑成绩（秒，公安司法体能测评）';
COMMENT ON COLUMN t_member_gaokao.fitness_pullup IS '引体向上次数（次，公安司法体能测评）';
COMMENT ON COLUMN t_member_gaokao.rank_source IS '位次来源（系统查询/用户自定义）';
COMMENT ON COLUMN t_member_gaokao.tuition_affordability IS '学费承受度（元/年，每年可承担上限）';
COMMENT ON COLUMN t_member_gaokao.political_review_status IS '政审情况（合格/不合格/未政审）';
COMMENT ON COLUMN t_member_gaokao.political_status IS '政治面貌（党员/预备党员/团员/群众）';
COMMENT ON COLUMN t_member_gaokao.household_type IS '户籍类型（农村户籍/城镇户籍）';
COMMENT ON COLUMN t_member_gaokao.intended_major IS '意向专业（AI 推荐核心输入）';
COMMENT ON COLUMN t_member_gaokao.target_city IS '意向城市';
COMMENT ON COLUMN t_member_gaokao.budget_total IS '四年总预算（元）';
COMMENT ON COLUMN t_member_gaokao.accept_abroad IS '是否接受出国（决定是否推荐中外合作）';

COMMIT;
