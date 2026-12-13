package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.dto.RolePermissionUpdateDto;
import com.buguagaoshu.tiktube.dto.RoleSaveDto;
import com.buguagaoshu.tiktube.entity.SysPermissionEntity;
import com.buguagaoshu.tiktube.entity.SysRoleEntity;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.vo.RoleView;

import java.util.List;
import java.util.Set;

/**
 * 角色与角色权限管理
 */
public interface RoleService {

    /**
     * 管理后台角色列表，附带用户数与权限数
     */
    List<RoleView> listRoles();

    /**
     * 全部权限点，按模块与排序返回
     */
    List<SysPermissionEntity> listPermissions();

    SysRoleEntity findByCode(String roleCode);

    ReturnCodeEnum saveRole(RoleSaveDto dto);

    ReturnCodeEnum updateRole(RoleSaveDto dto);

    ReturnCodeEnum deleteRole(Long roleId);

    /**
     * 角色已分配的权限ID集合
     */
    Set<Long> permissionIdsOf(Long roleId);

    /**
     * 覆盖式设置角色权限
     */
    ReturnCodeEnum updateRolePermissions(RolePermissionUpdateDto dto);

    /**
     * 启动时保证内置角色存在，并为 VIP 补上默认投稿权限
     */
    void ensureBuiltInRolesAndDefaults();
}
