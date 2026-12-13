package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 角色
 */
@Data
@TableName("sys_role")
public class SysRoleEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 角色标识，全局唯一，如 ROLE_ADMIN
     */
    private String roleCode;

    /**
     * 角色名称
     */
    private String roleName;

    /**
     * 角色描述
     */
    private String description;

    /**
     * 是否内置：0 否，1 是。内置角色不可删除、不可改标识
     */
    private Integer builtIn;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 状态：0 启用，1 停用
     */
    private Integer status;

    private Long createTime;

    private Long updateTime;
}
