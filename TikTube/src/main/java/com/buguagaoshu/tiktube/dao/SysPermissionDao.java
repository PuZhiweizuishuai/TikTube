package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.SysPermissionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 权限点
 */
@Mapper
public interface SysPermissionDao extends BaseMapper<SysPermissionEntity> {

    /**
     * 查询用户当前生效的全部权限码：只统计启用角色，且过滤已过期的角色绑定
     */
    @Select("""
            SELECT DISTINCT p.perm_code
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            JOIN sys_user_role ur ON ur.role_id = rp.role_id
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId}
              AND r.status = 0
              AND (ur.expire_time IS NULL OR ur.expire_time > #{now})
            """)
    List<String> selectPermissionCodes(@Param("userId") long userId, @Param("now") long now);
}
