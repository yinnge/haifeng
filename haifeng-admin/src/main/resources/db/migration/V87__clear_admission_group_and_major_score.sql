-- ============================================================
-- V87 专业组「统一年份」改造 —— 清空专业组与专业明细存量数据
--
-- 背景：改造前同一专业组按招生年份拆成 24/25/26 三条，每条 history
--       只有自己那一年，导致查询只出单年数据。改造后专业组跨年唯一，
--       group.year 统一为常量（见 haifeng.admission.unified-year），
--       真实分数年份记在明细 history[].year。
--
-- 目的：删掉按旧逻辑导入的存量数据，用新模板重新导入，让三年的
--       history 自动累积到同一条组。
--
-- ⚠️ 执行后必须：在后台「专业组导入」用改造后的 xlsx
--    （表头「年份」已改名为「分数年份」，值不变）重新上传 24/25/26 全部批次。
--
-- ⚠️ Flyway 按版本号执行且仅执行一次（记录 checksum）。本脚本只在本次
--    上线清一次库；日后若需再次清空，须新增更高版本号（V88...）脚本，
--    不要修改本文件内容，否则 checksum 校验失败导致启动报错。
--
-- 外键：t_admission_major_score.group_id -> t_admission_group(id) ON DELETE CASCADE，
--       故先清子表再清主表；不使用 CASCADE，避免波及可能的其它引用表。
-- ============================================================

TRUNCATE TABLE t_admission_major_score RESTART IDENTITY;
TRUNCATE TABLE t_admission_group RESTART IDENTITY;
