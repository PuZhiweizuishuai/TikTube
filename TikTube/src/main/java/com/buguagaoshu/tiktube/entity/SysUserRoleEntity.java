package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 用户角色关联。一个用户可以绑定多个角色，权限取并集；
 * expireTime 为空表示永久有效，非空时到期自动失效。
 */
@Data
@TableName("sys_user_role")
public class SysUserRoleEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long roleId;

    /**
     * 到期时间（毫秒时间戳），NULL 永久
     */
    private Long expireTime;

    private Long createTime;

    /**
     * 分配人ID，0 表示系统
     */
    private Long createUser;
}
