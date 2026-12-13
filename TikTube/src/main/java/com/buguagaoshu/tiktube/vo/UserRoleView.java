package com.buguagaoshu.tiktube.vo;

import lombok.Data;

/**
 * 用户当前生效的角色
 */
@Data
public class UserRoleView {

    /**
     * 用户角色绑定记录ID
     */
    private Long id;

    private Long userId;

    private Long roleId;

    private String roleCode;

    private String roleName;

    /**
     * 是否内置角色
     */
    private Integer builtIn;

    /**
     * 到期时间（毫秒时间戳），null 表示永久
     */
    private Long expireTime;
}
