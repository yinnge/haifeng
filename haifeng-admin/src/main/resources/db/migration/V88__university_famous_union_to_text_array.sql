-- ============================================
-- V88__university_famous_union_to_text_array.sql
-- t_universities.famous_union: VARCHAR(50) → TEXT[]
-- 业务背景：同一院校可同时属于多个知名联盟（如「C9」+「华东五校」），原单值列改为数组
-- 历史数据迁移：旧字符串按 中英文逗号/顿号 原地拆分为数组元素，无需人工搬数据
-- ============================================

-- 旧 btree 单列索引对数组包含查询（@>）无效，先删除（不存在则跳过）
DROP INDEX IF EXISTS idx_univ_famous_union;

ALTER TABLE t_universities
    ALTER COLUMN famous_union TYPE text[]
    USING (
        CASE
            WHEN famous_union IS NULL OR btrim(famous_union) = '' THEN NULL
            ELSE array_remove(regexp_split_to_array(btrim(famous_union), '\s*[,，、]\s*'), '')
        END
    );

COMMENT ON COLUMN t_universities.famous_union IS '知名联盟数组（C9/E9/华东五校等，可多值）';

-- GIN 索引支持 famous_union @> ARRAY['x']::text[] 包含筛选
CREATE INDEX idx_univ_famous_union ON t_universities USING GIN(famous_union);
