# 专业组全局配置 `t_admission_group_config`

表结构和初始数据由 Admin Flyway 迁移 `V94__create_admission_group_config.sql` 管理。应先完成迁移，再部署读取该配置的应用。

| 字段 | 类型 | 约束与用途 |
|---|---|---|
| `id` | `BIGINT` | 主键，固定为 `1`；主键与 `CHECK` 一起保证至多一行，不使用自增。 |
| `unified_year` | `SMALLINT` | 非空，范围 `2000` 至 `2100`，种子值 `2026`；专业组统一业务年份。 |
| `evaluation_round` | `VARCHAR(20)` | 非空、非纯空白，种子值 `第四轮`；不限定轮次枚举，按原值匹配学科评估数据。 |
| `created_at` | `TIMESTAMPTZ` | 非空，插入时默认 `NOW()`。 |
| `updated_at` | `TIMESTAMPTZ` | 非空，插入时默认 `NOW()`，更新时由 `fn_update_timestamp()` 刷新。 |

- App 和 Admin 通过 `AdmissionGroupConfigService.get()` 一次读取两个字段的同一份快照。Redis 只使用 `haifeng:admission:group-config:v1` 一个键，缓存有效期为 60 秒；未命中、缓存无效或 Redis 读取异常时查 PostgreSQL。Redis 写入失败不影响已读取的有效配置。数据库配置缺失或无效时抛出带表名、主键的异常，不回退到代码或 YAML 默认值。
- 当前没有管理端配置写接口。配置更新须保留 `id=1` 并在同一事务内维护两个字段，缓存通常在下一次过期后刷新。变更统一年份不会自动改写已有专业组的 `year` 或明细 `history`，应与对应年份数据变更协调。
- V94 为 `t_subject_evaluation` 增加索引 `idx_se_published_round_grade_university`，按 `(evaluation_round, evaluation_grade, university_id)` 索引 `status = 1` 的已发布数据。
