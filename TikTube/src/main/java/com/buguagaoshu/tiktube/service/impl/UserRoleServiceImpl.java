package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.buguagaoshu.tiktube.dao.SysRoleDao;
import com.buguagaoshu.tiktube.dao.SysUserRoleDao;
import com.buguagaoshu.tiktube.dto.UserRoleAssignDto;
import com.buguagaoshu.tiktube.entity.SysRoleEntity;
import com.buguagaoshu.tiktube.entity.SysUserRoleEntity;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.service.UserRoleService;
import com.buguagaoshu.tiktube.vo.UserRoleView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户角色绑定：一个用户可绑定多个角色，权限取并集；绑定可设置到期时间。
 */
@Service
public class UserRoleServiceImpl implements UserRoleService {

    private final SysUserRoleDao sysUserRoleDao;

    private final SysRoleDao sysRoleDao;

    private final PermissionService permissionService;

    @Autowired
    public UserRoleServiceImpl(SysUserRoleDao sysUserRoleDao,
                               SysRoleDao sysRoleDao,
                               PermissionService permissionService) {
        this.sysUserRoleDao = sysUserRoleDao;
        this.sysRoleDao = sysRoleDao;
        this.permissionService = permissionService;
    }

    @Override
    public List<UserRoleView> listActiveViews(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return sysUserRoleDao.selectRoleViews(userId, System.currentTimeMillis());
    }

    @Override
    public Map<Long, List<UserRoleView>> mapActiveViews(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<UserRoleView> views = sysUserRoleDao.selectRoleViewsByUserIds(userIds, System.currentTimeMillis());
        Map<Long, List<UserRoleView>> result = new HashMap<>();
        for (UserRoleView view : views) {
            result.computeIfAbsent(view.getUserId(), k -> new ArrayList<>()).add(view);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum replaceUserRoles(UserRoleAssignDto dto, long operatorId) {
        Long userId = dto.getUserId();
        if (userId == null) {
            return ReturnCodeEnum.LACK_ID;
        }
        long now = System.currentTimeMillis();
        Map<Long, SysRoleEntity> rolesById = sysRoleDao.selectList(new QueryWrapper<>()).stream()
                .collect(Collectors.toMap(SysRoleEntity::getId, r -> r));

        // 目标角色：过滤掉不存在的角色与已经过期的绑定
        Map<Long, Long> target = new LinkedHashMap<>();
        if (dto.getRoles() != null) {
            for (UserRoleAssignDto.Binding binding : dto.getRoles()) {
                SysRoleEntity role = rolesById.get(binding.getRoleId());
                if (role == null || role.getStatus() == null || role.getStatus() != 0) {
                    return ReturnCodeEnum.ROLE_NOT_FOUND;
                }
                if (binding.getExpireTime() != null && binding.getExpireTime() <= now) {
                    continue;
                }
                target.put(role.getId(), binding.getExpireTime());
            }
        }

        // 普通用户是基础角色，始终保留，避免用户失去所有角色
        SysRoleEntity userRole = rolesById.values().stream()
                .filter(r -> RoleTypeEnum.USER.getRole().equals(r.getRoleCode()))
                .findFirst().orElse(null);
        if (userRole == null) {
            return ReturnCodeEnum.ROLE_NOT_FOUND;
        }
        target.putIfAbsent(userRole.getId(), null);

        // 至少保留一个管理员，防止把最后一个管理员降级后无人能进后台
        boolean keepsAdmin = target.keySet().stream()
                .map(rolesById::get)
                .anyMatch(r -> r != null && RoleTypeEnum.ADMIN.getRole().equals(r.getRoleCode()));
        if (!keepsAdmin && hasActiveRole(userId, RoleTypeEnum.ADMIN.getRole(), now)) {
            Long otherAdmins = countActiveAdmins(now);
            if (otherAdmins != null && otherAdmins <= 1) {
                return ReturnCodeEnum.ROLE_LAST_ADMIN;
            }
        }

        sysUserRoleDao.delete(new QueryWrapper<SysUserRoleEntity>().eq("user_id", userId));
        for (Map.Entry<Long, Long> entry : target.entrySet()) {
            SysUserRoleEntity entity = new SysUserRoleEntity();
            entity.setUserId(userId);
            entity.setRoleId(entry.getKey());
            entity.setExpireTime(entry.getValue());
            entity.setCreateTime(now);
            entity.setCreateUser(operatorId);
            sysUserRoleDao.insert(entity);
        }
        permissionService.evictUser(userId);
        return ReturnCodeEnum.SUCCESS;
    }

    @Override
    public void bindRole(Long userId, String roleCode, Long expireTime, long operatorId) {
        if (userId == null || roleCode == null) {
            return;
        }
        SysRoleEntity role = sysRoleDao.selectOne(
                new QueryWrapper<SysRoleEntity>().eq("role_code", roleCode));
        if (role == null) {
            return;
        }
        SysUserRoleEntity entity = new SysUserRoleEntity();
        entity.setUserId(userId);
        entity.setRoleId(role.getId());
        entity.setExpireTime(expireTime);
        entity.setCreateTime(System.currentTimeMillis());
        entity.setCreateUser(operatorId);
        sysUserRoleDao.insert(entity);
        permissionService.evictUser(userId);
    }

    @Override
    public boolean hasRole(Long userId, String roleCode) {
        if (userId == null || roleCode == null) {
            return false;
        }
        return sysUserRoleDao.selectRoleCodes(userId, System.currentTimeMillis()).contains(roleCode);
    }

    private boolean hasActiveRole(Long userId, String roleCode, long now) {
        return sysUserRoleDao.selectRoleCodes(userId, now).contains(roleCode);
    }

    /**
     * 统计当前生效的管理员用户数
     */
    private Long countActiveAdmins(long now) {
        SysRoleEntity admin = sysRoleDao.selectOne(
                new QueryWrapper<SysRoleEntity>().eq("role_code", RoleTypeEnum.ADMIN.getRole()));
        if (admin == null) {
            return 0L;
        }
        return sysUserRoleDao.selectCount(new QueryWrapper<SysUserRoleEntity>()
                .eq("role_id", admin.getId())
                .and(w -> w.isNull("expire_time").or().gt("expire_time", now)));
    }
}
