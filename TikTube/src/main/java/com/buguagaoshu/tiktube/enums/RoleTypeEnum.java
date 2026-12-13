package com.buguagaoshu.tiktube.enums;

/**
 * 内置角色标识。
 *
 * <p>角色本身已经改为数据库可配置，这里只保留三个内置角色的稳定标识：
 * 系统启动时保证它们存在，业务代码只对这三个标识做特殊处理
 * （管理员隐式全权限、VIP 默认投稿权限、注册用户基础角色）。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 */
public enum RoleTypeEnum {
    /**
     * 角色
     */
    ADMIN("ROLE_ADMIN", "管理员"),
    VIP("ROLE_VIP", "VIP 用户"),
    USER("ROLE_USER", "普通用户"),
    ;

    private final String role;
    private final String message;

    RoleTypeEnum(String role, String message) {
        this.role = role;
        this.message = message;
    }

    public String getRole() {
        return role;
    }

    public String getMessage() {
        return message;
    }

    /**
     * 是否是内置角色标识
     */
    public static boolean check(String role) {
        for (RoleTypeEnum r : RoleTypeEnum.values()) {
            if (r.getRole().equals(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 内置角色显示名；自定义角色请使用数据库中的 role_name
     */
    public static String getRoleMessage(String role) {
        for (RoleTypeEnum r : RoleTypeEnum.values()) {
            if (r.getRole().equals(role)) {
                return r.getMessage();
            }
        }
        return role;
    }
}
