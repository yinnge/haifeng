-- V89__optimize_admission_group_query_indexes.sql
-- 专业组查询（app：/api/v1/app/admission/group/page）索引优化。
--
-- 背景：
--   1) 该 SQL 固定 `ORDER BY year DESC, min_rank ASC NULLS LAST, id ASC`，但原有索引
--      idx_ag_list_query(province, batch, year, min_rank) 因为 batch 走的是
--      (batch = ? OR batch LIKE ? OR ? LIKE '%'||batch||'%') 的 OR 组合而无法整体命中，
--      导致每次查询都要对全量候选行排序。新增与排序完全对齐的有序索引后，
--      LIMIT/OFFSET 可以走 index scan 并在取够行数后提前终止。
--   2) 四个搜索条件都是 LIKE '%关键词%'（院校名/城市/专业组名/招生代码），
--      B-Tree 索引完全用不上，需要 pg_trgm 的 GIN 索引才能走索引扫描。
--      注意：pg_trgm 需要超级用户或有权限的账号创建。若当前迁移账号无权安装扩展，
--      这里会跳过（仅记录 NOTICE），查询仍然正确，只是这些模糊搜索走顺序扫描。
--
-- 说明：迁移账号无 pg_trgm 权限时，后续可由 DBA 手工执行：
--   CREATE EXTENSION IF NOT EXISTS pg_trgm;
--   CREATE INDEX ... (见下方同名索引)

BEGIN;

-- ===========================================================
-- 1. 列表排序索引（与 ORDER BY 完全一致）
-- ===========================================================
CREATE INDEX IF NOT EXISTS idx_ag_app_list
    ON t_admission_group (province, year DESC, min_rank ASC NULLS LAST, id)
    WHERE is_deleted = FALSE;

-- ===========================================================
-- 2. 模糊搜索 trigram 索引（扩展不可用时自动跳过）
-- ===========================================================
DO $$
BEGIN
    BEGIN
        CREATE EXTENSION IF NOT EXISTS pg_trgm;
    EXCEPTION WHEN OTHERS THEN
        RAISE NOTICE 'pg_trgm 扩展不可用（%），跳过模糊搜索索引，模糊搜索将走顺序扫描', SQLERRM;
    END;

    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_trgm') THEN
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ag_university_name_trgm
                 ON t_admission_group USING GIN (university_name gin_trgm_ops)
                 WHERE is_deleted = FALSE';
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ag_city_name_trgm
                 ON t_admission_group USING GIN (city_name gin_trgm_ops)
                 WHERE is_deleted = FALSE';
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ag_group_name_trgm
                 ON t_admission_group USING GIN (group_name gin_trgm_ops)
                 WHERE is_deleted = FALSE';
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ag_enrollment_code_trgm
                 ON t_admission_group USING GIN (enrollment_code gin_trgm_ops)
                 WHERE is_deleted = FALSE';
    ELSE
        RAISE NOTICE '未安装 pg_trgm，已跳过一个或多个模糊搜索索引';
    END IF;
END $$;

-- ===========================================================
-- 3. 刷新统计信息，让规划器用上新索引（V87 刚清过数据）
-- ===========================================================
ANALYZE t_admission_group;
ANALYZE t_admission_major_score;

COMMIT;
