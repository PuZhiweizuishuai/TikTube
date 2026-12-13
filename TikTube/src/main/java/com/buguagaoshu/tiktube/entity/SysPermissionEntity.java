package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 权限点。由 {@link com.buguagaoshu.tiktube.enums.PermissionEnum} 在启动时同步。
 */
@Data
@TableName("sys_permission")
public class SysPermissionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 权限码，如 admin:user:view
     */
    private String permCode;

    /**
     * 权限名称
     */
    private String permName;

    /**
     * 权限类型：MENU/BUTTON/API
     */
    private String permType;

    /**
     * 所属模块，用于前端分组展示
     */
    private String module;

    private String description;

    private Integer sort;

    /**
     * 是否代码内置
     */
    private Integer builtIn;

    private Long createTime;
}
