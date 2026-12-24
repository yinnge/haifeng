package com.haifeng.common.aspect;

import com.haifeng.common.annotation.RequireAdminModule;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireTeacher;
import com.haifeng.common.annotation.RequireVip;
import com.haifeng.common.annotation.RequireVipOrTeacher;
import com.haifeng.common.entity.user.Member;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.mapper.permission.SysAdminMapper;
import com.haifeng.common.mapper.user.MemberMapper;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.security.AuthUser;
import com.haifeng.common.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * 认证权限切面
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(1)
public class AuthAspect {

    private final SysAdminMapper adminMapper;
    private final MemberMapper memberMapper;

    /**
     * 检查登录状态
     */
    @Before("@annotation(requireLogin) || @within(requireLogin)")
    public void checkLogin(JoinPoint joinPoint, RequireLogin requireLogin) {
        // 方法级注解优先
        RequireLogin annotation = getMethodAnnotation(joinPoint, RequireLogin.class);
        if (annotation == null) {
            annotation = requireLogin;
        }

        AuthUser currentUser = SecurityUtil.getCurrentUser();
        if (currentUser == null) {
            log.warn("用户未登录，拒绝访问: {}", joinPoint.getSignature().toShortString());
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        // 检查用户类型限制
        String requiredUserType = annotation.userType();
        if (!requiredUserType.isEmpty()) {
            if (!requiredUserType.equals(currentUser.getUserType())) {
                log.warn("用户类型不匹配，拒绝访问: 需要={}, 实际={}",
                        requiredUserType, currentUser.getUserType());
                throw new BusinessException(ResultCode.FORBIDDEN);
            }
        }
    }

    /**
     * 检查VIP权限（会员统一档位）
     */
    @Before("@annotation(requireVip) || @within(requireVip)")
    public void checkVip(JoinPoint joinPoint, RequireVip requireVip) {
        AuthUser currentUser = SecurityUtil.getCurrentUser();
        if (currentUser == null) {
            log.warn("用户未登录，拒绝VIP访问: {}", joinPoint.getSignature().toShortString());
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        // 快速路径：token 已声明 VIP
        if (currentUser.isVip()) {
            return;
        }

        // 实时校验：admin 可能刚升级会员，token 中 memberType 尚未刷新（避免用户必须重登才能用 VIP）。
        // 会员类型变更不再 bump tokenVersion，故此处回退 DB 查询保证 VIP 立即生效。
        if (currentUser.isMember() && currentUser.getUserId() != null) {
            Member member = memberMapper.selectById(currentUser.getUserId());
            if (member != null && !member.getDeleted() && member.isVipActive()) {
                return;
            }
        }

        log.warn("用户非VIP，拒绝访问: userId={}, memberType={}",
                currentUser.getUserId(), currentUser.getMemberType());
        throw new BusinessException(ResultCode.VIP_REQUIRED);
    }

    /**
     * 检查 VIP 或老师身份（PDF 报告导出场景：付费 VIP 与获授老师身份均可使用获赠次数）
     */
    @Before("@annotation(requireVipOrTeacher) || @within(requireVipOrTeacher)")
    public void checkVipOrTeacher(JoinPoint joinPoint, RequireVipOrTeacher requireVipOrTeacher) {
        AuthUser currentUser = SecurityUtil.getCurrentUser();
        if (currentUser == null) {
            log.warn("用户未登录，拒绝访问: {}", joinPoint.getSignature().toShortString());
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        // 快速路径：token 已声明 VIP 或老师身份
        if (currentUser.isVip() || currentUser.isTeacher()) {
            return;
        }

        // 实时校验：会员升级/老师授予不 bump tokenVersion，回退 DB 保证实时生效
        if (currentUser.isMember() && currentUser.getUserId() != null) {
            Member member = memberMapper.selectById(currentUser.getUserId());
            if (member != null && !member.getDeleted()
                    && (member.isVipActive() || Boolean.TRUE.equals(member.getTeacher()))) {
                return;
            }
        }

        log.warn("用户非VIP且非老师，拒绝访问: userId={}, memberType={}",
                currentUser.getUserId(), currentUser.getMemberType());
        throw new BusinessException(ResultCode.VIP_REQUIRED);
    }

    /**
     * 检查老师身份（叠加在会员体系之上，独立于 member_type）
     */
    @Before("@annotation(requireTeacher) || @within(requireTeacher)")
    public void checkTeacher(JoinPoint joinPoint, RequireTeacher requireTeacher) {
        AuthUser currentUser = SecurityUtil.getCurrentUser();
        if (currentUser == null) {
            log.warn("用户未登录，拒绝老师专属访问: {}", joinPoint.getSignature().toShortString());
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        // 快速路径：token 已声明老师身份
        if (currentUser.isTeacher()) {
            return;
        }

        // 实时校验：管理员可能刚授予老师身份，token 中 teacher 尚未刷新（避免用户必须重登才能用老师权限）。
        // 老师身份变更不 bump tokenVersion，故此处回退 DB 查询保证实时生效。
        if (currentUser.isMember() && currentUser.getUserId() != null) {
            Member member = memberMapper.selectById(currentUser.getUserId());
            if (member != null && !member.getDeleted() && Boolean.TRUE.equals(member.getTeacher())) {
                return;
            }
        }

        log.warn("用户非老师身份，拒绝访问: userId={}, isTeacher={}",
                currentUser.getUserId(), currentUser.isTeacher());
        throw new BusinessException(ResultCode.TEACHER_REQUIRED);
    }

    /**
     * 检查管理员模块权限
     */
    @Before("@annotation(requireAdminModule) || @within(requireAdminModule)")
    public void checkAdminModule(JoinPoint joinPoint, RequireAdminModule requireAdminModule) {
        RequireAdminModule annotation = getMethodAnnotation(joinPoint, RequireAdminModule.class);
        if (annotation == null) {
            annotation = requireAdminModule;
        }

        AuthUser currentUser = SecurityUtil.getCurrentUser();
        if (currentUser == null || !currentUser.isAdmin()) {
            log.warn("非管理员用户，拒绝访问模块: {}", joinPoint.getSignature().toShortString());
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        String moduleCode = annotation.value();
        int count = adminMapper.countModulePermission(currentUser.getUserId(), moduleCode);
        if (count == 0) {
            log.warn("管理员无权访问模块，adminId={}, moduleCode={}", currentUser.getUserId(), moduleCode);
            throw new BusinessException(ResultCode.MODULE_FORBIDDEN);
        }
    }

    /**
     * 获取方法上的注解
     */
    private <T extends java.lang.annotation.Annotation> T getMethodAnnotation(
            JoinPoint joinPoint, Class<T> annotationClass) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        return method.getAnnotation(annotationClass);
    }
}
