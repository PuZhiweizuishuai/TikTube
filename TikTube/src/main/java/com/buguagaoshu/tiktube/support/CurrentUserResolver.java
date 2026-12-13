package com.buguagaoshu.tiktube.support;

import com.buguagaoshu.tiktube.exception.UserNotLoginException;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 当前登录用户解析器
 *
 * 收敛 <code>try { JwtUtil.getUserId(request) } catch (UserNotLoginException) { -1 }</code>
 * 这一惯用法（原实现散落在多个 service 中，且异常被静默吞掉）。
 *
 * 约定：
 *  - 未登录 → {@link CurrentUser#anonymous()}，userId = -1
 *  - 需要「必须登录」的场景仍然直接调用 JwtUtil.getUserId(request)，让它抛出未登录异常
 */
@Slf4j
@Component
public class CurrentUserResolver {

    private final PermissionService permissionService;

    @Autowired
    public CurrentUserResolver(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    /**
     * 解析当前请求的用户信息，未登录返回匿名用户。
     * 用户 ID 与角色、权限一次性解析完成，权限来自数据库并带短时缓存。
     */
    public CurrentUser resolve(HttpServletRequest request) {
        if (request == null) {
            return CurrentUser.anonymous();
        }
        long userId;
        try {
            userId = JwtUtil.getUserId(request);
        } catch (UserNotLoginException ignored) {
            return CurrentUser.anonymous();
        } catch (RuntimeException e) {
            // JWT 损坏等异常不应影响匿名浏览
            log.warn("解析当前用户 ID 失败，按未登录处理: {}", e.getMessage());
            return CurrentUser.anonymous();
        }
        if (userId == CurrentUser.ANONYMOUS_ID) {
            return CurrentUser.anonymous();
        }
        UserPermissionSnapshot snapshot;
        try {
            snapshot = permissionService.snapshotOf(userId);
        } catch (RuntimeException e) {
            log.warn("解析用户 {} 的权限失败，按无权限处理: {}", userId, e.getMessage());
            snapshot = UserPermissionSnapshot.EMPTY;
        }
        String primaryRole = snapshot.roles().isEmpty() ? null : snapshot.roles().getFirst().getRoleCode();
        return CurrentUser.of(userId, primaryRole, snapshot.permissions());
    }

    /** 当前用户 ID，未登录返回 -1 */
    public long currentUserIdOrAnonymous(HttpServletRequest request) {
        return resolve(request).getUserId();
    }

    /** 当前用户 ID，未登录返回 null */
    public Long currentUserIdOrNull(HttpServletRequest request) {
        return resolve(request).getUserIdOrNull();
    }

    public boolean isLogin(HttpServletRequest request) {
        return resolve(request).isLogin();
    }

    /** 是否拥有全部内容管理能力（原「是否管理员」语义） */
    public boolean isAdmin(HttpServletRequest request) {
        return resolve(request).isAdmin();
    }

    /** 当前主角色，未登录返回 null；仅用于展示 */
    public String currentRoleOrNull(HttpServletRequest request) {
        return resolve(request).getRole();
    }

    /** 是否为资源所有者或内容管理员 */
    public boolean isOwnerOrAdmin(Long ownerId, HttpServletRequest request) {
        return resolve(request).isOwnerOrAdmin(ownerId);
    }
}
