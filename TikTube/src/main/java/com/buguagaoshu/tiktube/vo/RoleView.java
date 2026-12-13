package com.buguagaoshu.tiktube.vo;

import lombok.Data;

/**
 * 管理后台角色列表项
 */
@Data
public class RoleView {

    private Long id;

    private String roleCode;

    private String roleName;

    private String description;

    private Integer builtIn;

    private Integer sort;

    /**
     * 状态：0 启用，1 停用
     */
    private Integer status;

    private Long createTime;

    private Long updateTime;

    /**
     * 绑定了该角色的用户数（只统计未过期的绑定）
     */
    private Long userCount;

    /**
     * 已分配的权限数量
     */
    private Long permissionCount;
}
