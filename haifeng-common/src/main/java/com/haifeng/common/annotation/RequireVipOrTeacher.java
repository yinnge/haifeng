package com.haifeng.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 需要 VIP 会员或老师身份注解。
 * 用于 PDF 报告导出等「付费 VIP 与获授老师身份均可按获赠次数使用」的场景，
 * 不放宽其它 VIP 专属接口的权限。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireVipOrTeacher {
}
