package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.support.RequirePermission;
import com.buguagaoshu.tiktube.utils.IpUtil;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 接口权限拦截器。
 *
 * <p>替代原先「/api/admin/** 一律只允许 ROLE_ADMIN」的硬编码判断：
 * 控制器通过 {@link RequirePermission} 声明访问所需权限码，权限与角色的关系由数据库动态配置。
 *
 * <p>/api/admin/** 下没有声明权限的接口默认拒绝，避免新增管理接口时漏加权限而直接对外开放。
 */
@Slf4j
@Service
public class PermissionInterceptor implements HandlerInterceptor {

    private static final String ADMIN_API_PREFIX = "/api/admin/";

    private final PermissionService permissionService;

    private final IpUtil ipUtil;

    @Autowired
    public PermissionInterceptor(PermissionService permissionService, IpUtil ipUtil) {
        this.permissionService = permissionService;
        this.ipUtil = ipUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        RequirePermission annotation = findAnnotation(handler);
        if (annotation == null) {
            String servletPath = request.getServletPath();
            if (servletPath != null && servletPath.startsWith(ADMIN_API_PREFIX)) {
                // 管理接口必须显式声明权限，漏标即拒绝
                log.error("管理接口 {} 未声明 @RequirePermission，已按无权限拦截", servletPath);
                forbidden(response);
                return false;
            }
            return true;
        }

        Claims claims = JwtUtil.getUser(request);
        if (claims == null) {
            unauthorized(response);
            return false;
        }
        long userId;
        try {
            userId = Long.parseLong(claims.getId());
        } catch (NumberFormatException e) {
            unauthorized(response);
            return false;
        }

        UserPermissionSnapshot snapshot = permissionService.snapshotOf(userId);
        boolean allowed = annotation.logical() == RequirePermission.Logical.ALL
                ? snapshot.hasAll(annotation.value())
                : snapshot.hasAny(annotation.value());
        if (allowed) {
            return true;
        }
        log.warn("用户 {} 访问 {} 缺少权限 {}，访问 IP：{}",
                userId, request.getServletPath(), String.join(",", annotation.value()), ipUtil.getIpAddr(request));
        forbidden(response);
        return false;
    }

    private RequirePermission findAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return null;
        }
        RequirePermission annotation = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), RequirePermission.class);
        if (annotation != null) {
            return annotation;
        }
        return AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getBeanType(), RequirePermission.class);
    }

    private void unauthorized(HttpServletResponse response) throws Exception {
        write(response, HttpServletResponse.SC_UNAUTHORIZED, 0, "登录过期或未登录");
    }

    private void forbidden(HttpServletResponse response) throws Exception {
        write(response, HttpServletResponse.SC_FORBIDDEN,
                ReturnCodeEnum.NO_POWER.getCode(), ReturnCodeEnum.NO_POWER.getMsg());
    }

    private void write(HttpServletResponse response, int httpStatus, int status, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(httpStatus);
        Map<String, Object> result = new HashMap<>();
        result.put("status", status);
        result.put("message", message);
        result.put("timestamp", LocalDateTime.now().toString());
        PrintWriter writer = response.getWriter();
        writer.write(new ObjectMapper().writeValueAsString(result));
        writer.flush();
        writer.close();
    }
}
