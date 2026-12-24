-- V105__reorg_gaokao_admission_modules.sql
-- 高考填报模块目录重构（复用既有二级模块行，保留角色-模块绑定）：
--   二级「高考填报列表」= 专业组列表 / 专业明细列表 / 招生类型字典
--   二级「高考填报配置」= 省份改革配置 / 一分一段位次 / 批次字典管理 / 分数线管理
-- 新增三级模块「招生类型字典」(algo_admission_plan_type)，并默认授予超级管理员
-- 及所有已拥有「专业组列表」权限的角色。

BEGIN;

-- ========== 二级目录改名 ==========
UPDATE sys_module
SET module_name = '高考填报列表', path = '/algorithm/admission', sort_order = 1
WHERE module_code = 'algo_admission';

UPDATE sys_module
SET module_name = '高考填报配置', path = '/algorithm/admission-config', sort_order = 2
WHERE module_code = 'algo_score';

-- ========== 三级目录：高考填报列表 ==========
UPDATE sys_module
SET module_name = '专业组列表', path = '/algorithm/admission/group', sort_order = 1
WHERE module_code = 'algo_admission_grp';

UPDATE sys_module
SET module_name = '专业明细列表', path = '/algorithm/admission/major-score', sort_order = 2
WHERE module_code = 'algo_admission_dtl';

INSERT INTO sys_module (id, module_name, module_code, parent_id, level, path, sort_order)
SELECT 2074728249900000003, '招生类型字典', 'algo_admission_plan_type', p.id, 3, '/algorithm/admission/plan-type', 3
FROM sys_module p
WHERE p.module_code = 'algo_admission'
ON CONFLICT (module_code) DO NOTHING;

-- ========== 三级目录：高考填报配置 ==========
UPDATE sys_module
SET module_name = '省份改革配置', path = '/algorithm/admission-config/province-reform', sort_order = 1
WHERE module_code = 'algo_score_prov';

UPDATE sys_module
SET module_name = '一分一段位次', path = '/algorithm/admission-config/score-rank', sort_order = 2
WHERE module_code = 'algo_score_rank';

UPDATE sys_module
SET module_name = '批次字典管理', path = '/algorithm/admission-config/batch', sort_order = 3
WHERE module_code = 'algo_score_batch';

UPDATE sys_module
SET module_name = '分数线管理', path = '/algorithm/admission-config/score-line', sort_order = 4
WHERE module_code = 'algo_score_line';

-- ========== 角色-模块绑定：默认添加新模块 ==========
-- 超级管理员默认拥有全部模块
INSERT INTO sys_role_module (id, role_id, module_id)
SELECT 2074728249900000103, r.id, m.id
FROM sys_role r
JOIN sys_module m ON m.module_code = 'algo_admission_plan_type'
WHERE r.role_code = 'super_admin'
ON CONFLICT (role_id, module_id) DO NOTHING;

-- 其余角色若原有「专业组列表」权限，同步授予「招生类型字典」
INSERT INTO sys_role_module (id, role_id, module_id)
SELECT rm.id + 3000000000000000, rm.role_id, m.id
FROM sys_role_module rm
JOIN sys_module old_m ON old_m.id = rm.module_id AND old_m.module_code = 'algo_admission_grp'
JOIN sys_module m ON m.module_code = 'algo_admission_plan_type'
ON CONFLICT (role_id, module_id) DO NOTHING;

COMMIT;
