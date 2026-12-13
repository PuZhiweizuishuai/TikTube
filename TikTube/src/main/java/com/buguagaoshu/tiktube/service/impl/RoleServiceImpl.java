package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.buguagaoshu.tiktube.dao.SysPermissionDao;
import com.buguagaoshu.tiktube.dao.SysRoleDao;
import com.buguagaoshu.tiktube.dao.SysRolePermissionDao;
import com.buguagaoshu.tiktube.dao.SysUserRoleDao;
import com.buguagaoshu.tiktube.dto.RolePermissionUpdateDto;
import com.buguagaoshu.tiktube.dto.RoleSaveDto;
import com.buguagaoshu.tiktube.entity.SysPermissionEntity;
import com.buguagaoshu.tiktube.entity.SysRoleEntity;
import com.buguagaoshu.tiktube.entity.SysRolePermissionEntity;
import com.buguagaoshu.tiktube.entity.SysUserRoleEntity;
import com.buguagaoshu.tiktube.enums.PermissionEnum;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.service.RoleService;
import com.buguagaoshu.tiktube.vo.RoleView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 角色管理。角色本身是数据，可动态增删改；权限点由 {@link PermissionEnum} 定义并启动时同步。
 */
@Service
public class RoleServiceImpl implements RoleService {

    private final SysRoleDao sysRoleDao;

    private final SysPermissionDao sysPermissionDao;

    private final SysRolePermissionDao sysRolePermissionDao;

    private final SysUserRoleDao sysUserRoleDao;

    private final PermissionService permissionService;

    @Autowired
    public RoleServiceImpl(SysRoleDao sysRoleDao,
                           SysPermissionDao sysPermissionDao,
                           SysRolePermissionDao sysRolePermissionDao,
                           SysUserRoleDao sysUserRoleDao,
                           PermissionService permissionService) {
        this.sysRoleDao = sysRoleDao;
        this.sysPermissionDao = sysPermissionDao;
        this.sysRolePermissionDao = sysRolePermissionDao;
        this.sysUserRoleDao = sysUserRoleDao;
        this.permissionService = permissionService;
    }

    @Override
    public List<RoleView> listRoles() {
        List<SysRoleEntity> roles = sysRoleDao.selectList(new QueryWrapper<SysRoleEntity>()
                .orderByAsc("sort")
                .orderByAsc("id"));
        long now = System.currentTimeMillis();
        List<RoleView> views = roles.stream().map(role -> {
            RoleView view = new RoleView();
            view.setId(role.getId());
            view.setRoleCode(role.getRoleCode());
            view.setRoleName(role.getRoleName());
            view.setDescription(role.getDescription());
            view.setBuiltIn(role.getBuiltIn());
            view.setSort(role.getSort());
            view.setStatus(role.getStatus());
            view.setCreateTime(role.getCreateTime());
            view.setUpdateTime(role.getUpdateTime());
            view.setUserCount(sysUserRoleDao.selectCount(new QueryWrapper<SysUserRoleEntity>()
                    .eq("role_id", role.getId())
                    .and(w -> w.isNull("expire_time").or().gt("expire_time", now))));
            view.setPermissionCount(sysRolePermissionDao.selectCount(new QueryWrapper<SysRolePermissionEntity>()
                    .eq("role_id", role.getId())));
            return view;
        }).collect(Collectors.toList());
        return views;
    }

    @Override
    public List<SysPermissionEntity> listPermissions() {
        return sysPermissionDao.selectList(new QueryWrapper<SysPermissionEntity>()
                .orderByAsc("sort")
                .orderByAsc("id"));
    }

    @Override
    public SysRoleEntity findByCode(String roleCode) {
        if (roleCode == null || roleCode.isEmpty()) {
            return null;
        }
        return sysRoleDao.selectOne(new QueryWrapper<SysRoleEntity>().eq("role_code", roleCode));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum saveRole(RoleSaveDto dto) {
        if (findByCode(dto.getRoleCode()) != null) {
            return ReturnCodeEnum.ROLE_CODE_EXISTS;
        }
        long now = System.currentTimeMillis();
        SysRoleEntity role = new SysRoleEntity();
        role.setRoleCode(dto.getRoleCode());
        role.setRoleName(dto.getRoleName());
        role.setDescription(dto.getDescription());
        role.setBuiltIn(0);
        role.setSort(dto.getSort() == null ? 100 : dto.getSort());
        role.setStatus(dto.getStatus() == null ? 0 : dto.getStatus());
        role.setCreateTime(now);
        role.setUpdateTime(now);
        sysRoleDao.insert(role);
        permissionService.evictAll();
        return ReturnCodeEnum.SUCCESS;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum updateRole(RoleSaveDto dto) {
        if (dto.getId() == null) {
            return ReturnCodeEnum.LACK_ID;
        }
        SysRoleEntity role = sysRoleDao.selectById(dto.getId());
        if (role == null) {
            return ReturnCodeEnum.ROLE_NOT_FOUND;
        }
        boolean builtIn = role.getBuiltIn() != null && role.getBuiltIn() == 1;
        if (builtIn && !role.getRoleCode().equals(dto.getRoleCode())) {
            return ReturnCodeEnum.ROLE_BUILT_IN;
        }
        SysRoleEntity sameCode = findByCode(dto.getRoleCode());
        if (sameCode != null && !sameCode.getId().equals(role.getId())) {
            return ReturnCodeEnum.ROLE_CODE_EXISTS;
        }
        // 管理员角色不允许停用，否则可能把整个系统锁死
        if (RoleTypeEnum.ADMIN.getRole().equals(role.getRoleCode())
                && dto.getStatus() != null && dto.getStatus() == 1) {
            return ReturnCodeEnum.ROLE_LAST_ADMIN;
        }
        role.setRoleCode(dto.getRoleCode());
        role.setRoleName(dto.getRoleName());
        role.setDescription(dto.getDescription());
        role.setSort(dto.getSort() == null ? role.getSort() : dto.getSort());
        role.setStatus(dto.getStatus() == null ? role.getStatus() : dto.getStatus());
        role.setUpdateTime(System.currentTimeMillis());
        sysRoleDao.updateById(role);
        permissionService.evictAll();
        return ReturnCodeEnum.SUCCESS;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum deleteRole(Long roleId) {
        SysRoleEntity role = sysRoleDao.selectById(roleId);
        if (role == null) {
            return ReturnCodeEnum.ROLE_NOT_FOUND;
        }
        if (role.getBuiltIn() != null && role.getBuiltIn() == 1) {
            return ReturnCodeEnum.ROLE_BUILT_IN;
        }
        Long activeUsers = sysUserRoleDao.selectCount(new QueryWrapper<SysUserRoleEntity>()
                .eq("role_id", roleId)
                .and(w -> w.isNull("expire_time").or().gt("expire_time", System.currentTimeMillis())));
        if (activeUsers != null && activeUsers > 0) {
            return ReturnCodeEnum.ROLE_HAS_USERS;
        }
        sysUserRoleDao.delete(new QueryWrapper<SysUserRoleEntity>().eq("role_id", roleId));
        sysRolePermissionDao.delete(new QueryWrapper<SysRolePermissionEntity>().eq("role_id", roleId));
        sysRoleDao.deleteById(roleId);
        permissionService.evictAll();
        return ReturnCodeEnum.SUCCESS;
    }

    @Override
    public Set<Long> permissionIdsOf(Long roleId) {
        List<SysRolePermissionEntity> list = sysRolePermissionDao.selectList(
                new QueryWrapper<SysRolePermissionEntity>().eq("role_id", roleId));
        return list.stream().map(SysRolePermissionEntity::getPermissionId).collect(Collectors.toSet());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum updateRolePermissions(RolePermissionUpdateDto dto) {
        SysRoleEntity role = sysRoleDao.selectById(dto.getRoleId());
        if (role == null) {
            return ReturnCodeEnum.ROLE_NOT_FOUND;
        }
        // 管理员角色隐式拥有全部权限，不接受手工授权，避免被改少后无法管理后台
        if (RoleTypeEnum.ADMIN.getRole().equals(role.getRoleCode())) {
            return ReturnCodeEnum.ROLE_BUILT_IN;
        }
        Set<Long> targetIds = dto.getPermissionIds() == null
                ? Set.of() : new HashSet<>(dto.getPermissionIds());
        if (!targetIds.isEmpty()) {
            Map<Long, SysPermissionEntity> existing = sysPermissionDao.selectBatchIds(targetIds).stream()
                    .collect(Collectors.toMap(SysPermissionEntity::getId, Function.identity()));
            if (existing.size() != targetIds.size()) {
                return ReturnCodeEnum.DATA_VALID_EXCEPTION;
            }
            // 只要授予了任意一个管理端权限，就自动补上「进入管理中心」，
            // 避免管理员给新角色配了模块权限却进不了后台
            boolean hasAdminPermission = existing.values().stream()
                    .anyMatch(permission -> permission.getPermCode().startsWith("admin:"));
            if (hasAdminPermission) {
                SysPermissionEntity access = sysPermissionDao.selectOne(
                        new QueryWrapper<SysPermissionEntity>()
                                .eq("perm_code", PermissionEnum.ADMIN_ACCESS.getCode()));
                if (access != null) {
                    targetIds.add(access.getId());
                }
            }
        }
        sysRolePermissionDao.delete(new QueryWrapper<SysRolePermissionEntity>()
                .eq("role_id", dto.getRoleId()));
        long now = System.currentTimeMillis();
        for (Long permissionId : targetIds) {
            SysRolePermissionEntity relation = new SysRolePermissionEntity();
            relation.setRoleId(dto.getRoleId());
            relation.setPermissionId(permissionId);
            relation.setCreateTime(now);
            sysRolePermissionDao.insert(relation);
        }
        permissionService.evictAll();
        return ReturnCodeEnum.SUCCESS;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureBuiltInRolesAndDefaults() {
        long now = System.currentTimeMillis();
        for (RoleTypeEnum builtIn : RoleTypeEnum.values()) {
            if (findByCode(builtIn.getRole()) != null) {
                continue;
            }
            SysRoleEntity role = new SysRoleEntity();
            role.setRoleCode(builtIn.getRole());
            role.setRoleName(builtIn.getMessage());
            role.setDescription("系统内置角色");
            role.setBuiltIn(1);
            role.setSort(builtIn == RoleTypeEnum.USER ? 99 : builtIn.ordinal() + 1);
            role.setStatus(0);
            role.setCreateTime(now);
            role.setUpdateTime(now);
            sysRoleDao.insert(role);
        }

        // VIP 的默认投稿能力只在「整张角色权限表还是空」时补齐：
        // 首次升级到 RBAC 时给 VIP 一个与旧行为一致的起点；
        // 之后管理员无论怎么调整权限，重启都不会覆盖配置
        Long totalGranted = sysRolePermissionDao.selectCount(new QueryWrapper<>());
        if (totalGranted != null && totalGranted > 0) {
            return;
        }
        SysRoleEntity vip = findByCode(RoleTypeEnum.VIP.getRole());
        if (vip == null) {
            return;
        }
        List<String> defaults = List.of(
                PermissionEnum.POST_VIDEO.getCode(),
                PermissionEnum.POST_ARTICLE.getCode(),
                PermissionEnum.POST_MANAGE.getCode());
        List<SysPermissionEntity> permissions = sysPermissionDao.selectList(
                new QueryWrapper<SysPermissionEntity>().in("perm_code", defaults));
        for (SysPermissionEntity permission : permissions) {
            SysRolePermissionEntity relation = new SysRolePermissionEntity();
            relation.setRoleId(vip.getId());
            relation.setPermissionId(permission.getId());
            relation.setCreateTime(now);
            sysRolePermissionDao.insert(relation);
        }
        permissionService.evictAll();
    }
}
