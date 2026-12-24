package com.haifeng.common.constant;

/**
 * Redis Key 常量
 */
public final class RedisKeyConstant {

    private RedisKeyConstant() {
    }

    /**
     * Token 相关
     */
    public static final String TOKEN_REFRESH_PREFIX = "haifeng:token:refresh:";

    /**
     * 用户信息缓存
     */
    public static final String MEMBER_INFO_PREFIX = "haifeng:member:info:";

    /**
     * 接口限流
     */
    public static final String LIMIT_API_PREFIX = "haifeng:limit:api:";

    /**
     * 验证码
     */
    public static final String CAPTCHA_PREFIX = "haifeng:captcha:";

    /**
     * 管理员登录失败计数
     */
    public static final String ADMIN_LOGIN_FAIL_PREFIX = "haifeng:admin:login:fail:";

    /**
     * 管理员 TOTP 预认证
     */
    public static final String ADMIN_PRE_AUTH_PREFIX = "haifeng:admin:pre-auth:";

    /**
     * 安全系数 ZSet 缓存
     * member: groupId, score: safetyLevel (0.00~1.00)
     */
    public static final String ALGO_SAFETY_ZSET_PREFIX = "haifeng:algo:safety:zset:";

    /**
     * 安全系数全量计算分布式锁
     */
    public static final String ALGO_SAFETY_LOCK_PREFIX = "haifeng:algo:safety:lock:";

    /**
     * 志愿方案默认数量限制缓存
     * value: WishPlanLimitVO (5 个字段: 搏/冲/稳/保/垫)
     */
    public static final String WISH_PLAN_DEFAULT_LIMITS_KEY = "haifeng:wish-plan:default-limits";

    /**
     * 单次付费/授予老师发放的 PDF 配额次数（api_number）缓存
     * value: Integer（每次发放的 PDF 报告导出次数，不按日重置）
     */
    public static final String API_NUMBER_CACHE_KEY = "sys:api_number";

    /**
     * 获取 RefreshToken 的 Redis Key
     *
     * @param userId   用户ID
     * @param userType 用户类型（admin/member）
     * @return Redis Key
     */
    public static String getRefreshTokenKey(Long userId, String userType) {
        return TOKEN_REFRESH_PREFIX + userType + ":" + userId;
    }

    /**
     * 获取用户信息缓存 Key
     *
     * @param userId 用户ID
     * @return Redis Key
     */
    public static String getMemberInfoKey(Long userId) {
        return MEMBER_INFO_PREFIX + userId;
    }

    /**
     * 获取接口限流 Key
     *
     * @param ip   IP地址
     * @param path 接口路径
     * @return Redis Key
     */
    public static String getLimitApiKey(String ip, String path) {
        return LIMIT_API_PREFIX + ip + ":" + path;
    }

    /**
     * 获取验证码 Redis Key
     *
     * @param uuid 验证码唯一标识
     * @return Redis Key
     */
    public static String getCaptchaKey(String uuid) {
        return CAPTCHA_PREFIX + uuid;
    }

    /**
     * Token 版本号
     */
    public static final String TOKEN_VERSION_PREFIX = "haifeng:token:version:";

    /**
     * 获取 Token 版本号 Key
     *
     * @param userId   用户ID
     * @param userType 用户类型（admin/member）
     * @return Redis Key
     */
    public static String getTokenVersionKey(Long userId, String userType) {
        return TOKEN_VERSION_PREFIX + userType + ":" + userId;
    }

    /**
     * 获取管理员登录失败计数 Key
     *
     * @param phone 手机号
     * @return Redis Key
     */
    public static String getAdminLoginFailKey(String phone) {
        return ADMIN_LOGIN_FAIL_PREFIX + phone;
    }

    /**
     * 获取管理员预认证 Key
     *
     * @param token 预认证令牌
     * @return Redis Key
     */
    public static String getAdminPreAuthKey(String token) {
        return ADMIN_PRE_AUTH_PREFIX + token;
    }

    /**
     * 获取安全系数 ZSet 缓存 Key
     *
     * @param memberId      用户ID
     * @param year          高考年份(按用户档案 gaokaoYear 强制带入,避免不同年份缓存串)
     * @param batch         批次
     * @param subjectFilter 是否启用选科筛选
     * @return Redis Key
     */
    public static String getAlgoSafetyZSetKey(Long memberId, Short year, String batch, boolean subjectFilter) {
        return ALGO_SAFETY_ZSET_PREFIX + memberId + ":" + year + ":" + batch + ":" + subjectFilter;
    }

    /**
     * 获取安全系数全量计算分布式锁 Key
     *
     * @param year 高考年份
     */
    public static String getAlgoSafetyLockKey(Long memberId, Short year, String batch, boolean subjectFilter) {
        return ALGO_SAFETY_LOCK_PREFIX + memberId + ":" + year + ":" + batch + ":" + subjectFilter;
    }

    /**
     * 大学 tags 字典缓存
     * value: List<String>(去重后的全部 tags)
     */
    public static final String UNIVERSITY_TAGS_DISTINCT_KEY = "haifeng:university:tags:distinct";

    /**
     * 志愿方案导出状态缓存
     * hash key: planId, field: major:{majorId}:isExported
     */
    public static final String WISH_EXPORT_PREFIX = "haifeng:wish:export:";

    /**
     * 获取志愿导出状态的 Redis Key
     */
    public static String getWishExportKey(Long memberId, Integer planId) {
        return WISH_EXPORT_PREFIX + memberId + ":" + planId;
    }

    /**
     * 获取志愿导出状态的 Redis Hash field
     */
    public static String getWishExportField(Integer majorSnapshotId) {
        return "major:" + majorSnapshotId + ":isExported";
    }

    /**
     * 短信验证码
     */
    public static final String SMS_CODE = "haifeng:sms:code:";
    public static final String SMS_SEND_COOL = "haifeng:sms:send:cool:";
    public static final String SMS_SEND_LIMIT = "haifeng:sms:send:limit:";
    public static final String SMS_VERIFY_FAIL = "haifeng:sms:verify:fail:";

    /**
     * 首页 - 公告缓存
     */
    public static final String HOME_ANNOUNCEMENT_LIST_PREFIX   = "haifeng:app:home:announcement:list:";
    public static final String HOME_ANNOUNCEMENT_DETAIL_PREFIX = "haifeng:app:home:announcement:detail:";

    /**
     * 首页 - 规划师缓存
     */
    public static final String HOME_PLANNER_LIST_PREFIX   = "haifeng:app:home:planner:list:";
    public static final String HOME_PLANNER_DETAIL_PREFIX = "haifeng:app:home:planner:detail:";

    /**
     * 首页 - 培训机构缓存
     * v2: 列表 VO 增加 coverImage（轮播首图），旧缓存反序列化后该字段为 null，换前缀强制回源
     */
    public static final String HOME_INSTITUTION_LIST_PREFIX   = "haifeng:app:home:institution:list:v2:";
    public static final String HOME_INSTITUTION_DETAIL_PREFIX = "haifeng:app:home:institution:detail:";

    /**
     * 约束字典 - 全量活跃列表缓存
     */
    public static final String CONSTRAINT_ACTIVE_LIST_KEY = "haifeng:constraint:active:list";

    /**
     * 文件下载/预览悲观锁（防误触重复点击）
     */
    public static final String FILELOAD_ACTION_LOCK_PREFIX = "haifeng:fileload:action:";

    /**
     * 文件下载/预览悲观锁 TTL（秒）
     */
    public static final long FILELOAD_ACTION_LOCK_TTL_SECONDS = 30L;

    /**
     * 获取文件下载/预览锁 Key
     *
     * @param fileId   文件ID
     * @param userId   用户ID
     * @param action   动作（download / preview）
     * @return Redis Key
     */
    public static String getFileloadActionLockKey(Long fileId, Long userId, String action) {
        return FILELOAD_ACTION_LOCK_PREFIX + fileId + ":" + userId + ":" + action;
    }

    /**
     * 带水印PDF生成锁前缀（同一文件只允许一个线程生成，其余线程等待结果）
     */
    public static final String WATERMARK_GEN_LOCK_PREFIX = "haifeng:watermark:gen:";

    /**
     * 获取带水印PDF生成锁 Key
     *
     * @param fileId 文件ID
     * @return Redis Key
     */
    public static String getWatermarkGenLockKey(Long fileId) {
        return WATERMARK_GEN_LOCK_PREFIX + fileId;
    }

    /**
     * 首页模块缓存 TTL（分钟）
     */
    public static final long HOME_CACHE_TTL_MINUTES = 30L;

    /**
     * PDF 预览签名 token
     * value: recordId（一次性使用，用完即删）
     */
    public static final String PDF_PREVIEW_TOKEN_PREFIX = "haifeng:pdf:preview:";

    /**
     * 获取 PDF 预览 token Key
     *
     * @param token 签名 token
     * @return Redis Key
     */
    public static String getPdfPreviewTokenKey(String token) {
        return PDF_PREVIEW_TOKEN_PREFIX + token;
    }

    /** 用户输入拼入缓存key时的最大长度 */
    private static final int MAX_INPUT_LENGTH_IN_KEY = 50;

    /**
     * 截断用户输入，防止超长字符串导致缓存key膨胀
     */
    private static String truncateForKey(String input) {
        if (input == null) return "";
        return input.length() > MAX_INPUT_LENGTH_IN_KEY
                ? input.substring(0, MAX_INPUT_LENGTH_IN_KEY)
                : input;
    }

    /**
     * 公告列表缓存 Key
     */
    public static String getAnnouncementListKey(int page, int size, String tag) {
        return HOME_ANNOUNCEMENT_LIST_PREFIX + "p=" + page + ":s=" + size + ":tag=" + truncateForKey(tag);
    }

    /**
     * 公告详情缓存 Key
     */
    public static String getAnnouncementDetailKey(Long id) {
        return HOME_ANNOUNCEMENT_DETAIL_PREFIX + id;
    }

    /**
     * 规划师列表缓存 Key（serviceTarget + province 参与维度，避免高考/考研两页串数据）
     */
    public static String getPlannerListKey(int page, int size, String serviceTarget, String province) {
        return HOME_PLANNER_LIST_PREFIX + "p=" + page + ":s=" + size
                + ":target=" + truncateForKey(serviceTarget)
                + ":province=" + truncateForKey(province);
    }

    /**
     * 规划师详情缓存 Key
     */
    public static String getPlannerDetailKey(Long id) {
        return HOME_PLANNER_DETAIL_PREFIX + id;
    }

    /**
     * 培训机构列表缓存 Key（name + category + province 参与维度，避免不同筛选串数据）
     */
    public static String getInstitutionListKey(int page, int size, String name, String category, String province) {
        return HOME_INSTITUTION_LIST_PREFIX + "p=" + page + ":s=" + size
                + ":name=" + truncateForKey(name)
                + ":category=" + truncateForKey(category)
                + ":province=" + truncateForKey(province);
    }

    /**
     * 培训机构详情缓存 Key
     */
    public static String getInstitutionDetailKey(Long id) {
        return HOME_INSTITUTION_DETAIL_PREFIX + id;
    }
}
