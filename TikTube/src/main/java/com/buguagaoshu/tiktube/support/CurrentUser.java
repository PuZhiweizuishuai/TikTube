package com.buguagaoshu.tiktube.support;

import java.util.Set;

/**
 * 当前请求用户的一次性解析结果
 *
 * 背景：全站到处写着
 * <pre>
 *   long userId = -1;
 *   try { userId = JwtUtil.getUserId(request); } catch (UserNotLoginException ignored) {}
 *   boolean isAdmin = false;
 *   try { if (ADMIN.equals(JwtUtil.getRole(request))) isAdmin = true; } catch (Exception e) {}
 * </pre>
 * 同一段逻辑在 ArticleServiceImpl / ArticleTextService / DanmakuServiceImpl 各写一遍，
 * 而且 getUserId / getRole 会被调用两次（重复解析 JWT）。
 * 这里把结果收敛成一个不可变对象，由 {@link CurrentUserResolver} 一次解析、多处复用。
 *
 * 角色与权限来自数据库中的用户角色绑定，JWT 里的角色只用于展示。
 */
public final class CurrentUser {

    /** 未登录用户的约定 ID，与项目中原有语义保持一致 */
    public static final long ANONYMOUS_ID = -1L;

    private static final CurrentUser ANONYMOUS = new CurrentUser(ANONYMOUS_ID, null, Set.of());

    private final long userId;

    /**
     * 主角色，仅用于展示；授权一律走 permissions
     */
    private final String role;

    private final Set<String> permissions;

    private CurrentUser(long userId, String role, Set<String> permissions) {
        this.userId = userId;
        this.role = role;
        this.permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    public static CurrentUser anonymous() {
        return ANONYMOUS;
    }

    public static CurrentUser of(long userId, String role, Set<String> permissions) {
        if (userId == ANONYMOUS_ID) {
            return ANONYMOUS;
        }
        return new CurrentUser(userId, role, permissions);
    }

    public long getUserId() {
        return userId;
    }

    /** 未登录时返回 null，便于直接写入可为 null 的字段 */
    public Long getUserIdOrNull() {
        return isLogin() ? userId : null;
    }

    public String getRole() {
        return role;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public boolean hasPermission(String code) {
        return code != null && permissions.contains(code);
    }

    public boolean isLogin() {
        return userId != ANONYMOUS_ID;
    }

    /**
     * 是否拥有跨用户内容管理能力（审核、删除他人内容、查看隐藏内容）。
     * 由权限码决定，不再等同于「角色是 ROLE_ADMIN」。
     */
    public boolean isAdmin() {
        return isLogin() && hasPermission(
                com.buguagaoshu.tiktube.enums.PermissionEnum.CONTENT_MANAGE_ANY.getCode());
    }

    /** 是否为该资源的所有者（未登录恒为 false） */
    public boolean isOwner(Long ownerId) {
        return isLogin() && ownerId != null && ownerId.longValue() == userId;
    }

    /** 是否为该资源的所有者或管理员 */
    public boolean isOwnerOrAdmin(Long ownerId) {
        return isAdmin() || isOwner(ownerId);
    }
}
