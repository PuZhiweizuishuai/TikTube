package com.buguagaoshu.tiktube.controller;

import com.buguagaoshu.tiktube.dto.RolePermissionUpdateDto;
import com.buguagaoshu.tiktube.dto.RoleSaveDto;
import com.buguagaoshu.tiktube.entity.SysRoleEntity;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.service.RoleService;
import com.buguagaoshu.tiktube.support.RequirePermission;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色与权限管理接口。
 *
 * <p>角色可动态增删改，角色与权限的对应关系保存在数据库；
 * 权限点本身由代码目录定义（{@link com.buguagaoshu.tiktube.enums.PermissionEnum}），
 * 后台只负责把权限分配给角色。
 */
@RestController
@RequestMapping("/api/admin")
public class RoleController {

    private final RoleService roleService;

    @Autowired
    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping("/role/list")
    @RequirePermission({"admin:role:view", "admin:user:role"})
    public ResponseDetails listRoles() {
        return ResponseDetails.ok().put("data", roleService.listRoles());
    }

    @GetMapping("/permission/list")
    @RequirePermission("admin:role:view")
    public ResponseDetails listPermissions() {
        return ResponseDetails.ok().put("data", roleService.listPermissions());
    }

    @GetMapping("/role/permissions/{roleId}")
    @RequirePermission("admin:role:view")
    public ResponseDetails rolePermissions(@PathVariable Long roleId) {
        return ResponseDetails.ok().put("data", roleService.permissionIdsOf(roleId));
    }

    @PostMapping("/role/save")
    @RequirePermission("admin:role:manage")
    public ResponseDetails saveRole(@Valid @RequestBody RoleSaveDto dto) {
        return ResponseDetails.ok(roleService.saveRole(dto));
    }

    @PostMapping("/role/update")
    @RequirePermission("admin:role:manage")
    public ResponseDetails updateRole(@Valid @RequestBody RoleSaveDto dto) {
        return ResponseDetails.ok(roleService.updateRole(dto));
    }

    @PostMapping("/role/delete")
    @RequirePermission("admin:role:manage")
    public ResponseDetails deleteRole(@RequestBody SysRoleEntity role) {
        if (role.getId() == null) {
            return ResponseDetails.ok(ReturnCodeEnum.LACK_ID);
        }
        return ResponseDetails.ok(roleService.deleteRole(role.getId()));
    }

    @PostMapping("/role/permissions")
    @RequirePermission("admin:role:manage")
    public ResponseDetails updateRolePermissions(@Valid @RequestBody RolePermissionUpdateDto dto) {
        return ResponseDetails.ok(roleService.updateRolePermissions(dto));
    }
}
