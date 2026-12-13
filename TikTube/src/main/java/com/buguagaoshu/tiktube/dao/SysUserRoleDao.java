package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.SysUserRoleEntity;
import com.buguagaoshu.tiktube.vo.UserRoleView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 用户角色关联
 */
@Mapper
public interface SysUserRoleDao extends BaseMapper<SysUserRoleEntity> {

    /**
     * 用户当前生效的角色标识，按角色排序返回
     */
    @Select("""
            SELECT r.role_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId}
              AND r.status = 0
              AND (ur.expire_time IS NULL OR ur.expire_time > #{now})
            ORDER BY r.sort, r.id
            """)
    List<String> selectRoleCodes(@Param("userId") long userId, @Param("now") long now);

    /**
     * 用户当前生效的角色明细
     */
    @Select("""
            SELECT ur.id, ur.user_id, ur.role_id, ur.expire_time,
                   r.role_code, r.role_name, r.built_in
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId}
              AND r.status = 0
              AND (ur.expire_time IS NULL OR ur.expire_time > #{now})
            ORDER BY r.sort, r.id
            """)
    List<UserRoleView> selectRoleViews(@Param("userId") long userId, @Param("now") long now);

    /**
     * 批量查询多个用户的生效角色，管理后台用户列表使用
     */
    @Select("""
            <script>
            SELECT ur.id, ur.user_id, ur.role_id, ur.expire_time,
                   r.role_code, r.role_name, r.built_in
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id IN
            <foreach collection="userIds" item="id" open="(" separator="," close=")">
                #{id}
            </foreach>
              AND r.status = 0
              AND (ur.expire_time IS NULL OR ur.expire_time > #{now})
            ORDER BY r.sort, r.id
            </script>
            """)
    List<UserRoleView> selectRoleViewsByUserIds(@Param("userIds") Collection<Long> userIds,
                                                @Param("now") long now);
}
