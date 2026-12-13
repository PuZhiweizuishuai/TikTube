package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.buguagaoshu.tiktube.cache.SharedCache;
import com.buguagaoshu.tiktube.cache.SharedCacheVersionStore;
import com.buguagaoshu.tiktube.dao.SysPermissionDao;
import com.buguagaoshu.tiktube.dao.SysUserRoleDao;
import com.buguagaoshu.tiktube.entity.SysPermissionEntity;
import com.buguagaoshu.tiktube.enums.PermissionEnum;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;
import com.buguagaoshu.tiktube.vo.UserRoleView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 权限解析。
 *
 * <p>权限来自数据库中的「用户 -> 角色 -> 权限」链路，JWT 只负责证明身份，不再承载权限，
 * 因此管理员调整角色权限后不需要强制所有用户重新登录。
 *
 * <p>每个用户解析一次后缓存 60 秒；角色、授权、用户角色发生变化时主动清除本实例缓存，
 * 并通过 {@link SharedCache#RBAC} 版本号通知其他实例清空，保证多实例部署下也能及时生效。
 */
@Slf4j
@Service
public class PermissionServiceImpl implements PermissionService {

    private static final long CACHE_TTL_MILLIS = 60_000L;

    private final SysUserRoleDao sysUserRoleDao;

    private final SysPermissionDao sysPermissionDao;

    private final SharedCacheVersionStore versionStore;

    private final Map<Long, Snapshot> cache = new ConcurrentHashMap<>();

    @Autowired
    public PermissionServiceImpl(SysUserRoleDao sysUserRoleDao,
                                 SysPermissionDao sysPermissionDao,
                                 SharedCacheVersionStore versionStore) {
        this.sysUserRoleDao = sysUserRoleDao;
        this.sysPermissionDao = sysPermissionDao;
        this.versionStore = versionStore;
    }

    private record Snapshot(long expireAt, UserPermissionSnapshot snapshot) {
    }

    @Override
    public UserPermissionSnapshot snapshotOf(Long userId) {
        if (userId == null || userId <= 0) {
            return UserPermissionSnapshot.EMPTY;
        }
        long now = System.currentTimeMillis();
        Snapshot cached = cache.get(userId);
        if (cached != null && cached.expireAt() > now) {
            return cached.snapshot();
        }
        return load(userId, now);
    }

    private UserPermissionSnapshot load(Long userId, long now) {
        List<String> roleCodes = sysUserRoleDao.selectRoleCodes(userId, now);
        Set<String> permissions;
        if (roleCodes.contains(RoleTypeEnum.ADMIN.getRole())) {
            // 超级管理员隐式拥有全部权限，新增权限点后无需回库补授权
            permissions = PermissionEnum.allCodes();
        } else {
            permissions = Set.copyOf(sysPermissionDao.selectPermissionCodes(userId, now));
        }
        List<UserRoleView> roles = sysUserRoleDao.selectRoleViews(userId, now);
        UserPermissionSnapshot snapshot = new UserPermissionSnapshot(
                Set.copyOf(new HashSet<>(permissions)), List.copyOf(roles));
        cache.put(userId, new Snapshot(now + CACHE_TTL_MILLIS, snapshot));
        return snapshot;
    }

    @Override
    public boolean hasPermission(Long userId, String code) {
        return snapshotOf(userId).has(code);
    }

    @Override
    public void evictUser(Long userId) {
        if (userId != null) {
            cache.remove(userId);
        }
        versionStore.markUpdated(SharedCache.RBAC);
    }

    @Override
    public void evictAll() {
        cache.clear();
        versionStore.markUpdated(SharedCache.RBAC);
    }

    @Override
    public void clearLocalCache() {
        cache.clear();
    }

    @Override
    public void syncCatalog() {
        Map<String, SysPermissionEntity> existing = new HashMap<>();
        for (SysPermissionEntity entity : sysPermissionDao.selectList(new QueryWrapper<>())) {
            existing.put(entity.getPermCode(), entity);
        }
        long now = System.currentTimeMillis();
        for (PermissionEnum permission : PermissionEnum.all()) {
            SysPermissionEntity entity = existing.get(permission.getCode());
            if (entity == null) {
                entity = new SysPermissionEntity();
                entity.setPermCode(permission.getCode());
                entity.setPermName(permission.getName());
                entity.setPermType(permission.getType());
                entity.setModule(permission.getModule());
                entity.setDescription(permission.getDescription());
                entity.setSort(permission.getSort());
                entity.setBuiltIn(1);
                entity.setCreateTime(now);
                sysPermissionDao.insert(entity);
                continue;
            }
            boolean changed = !permission.getName().equals(entity.getPermName())
                    || !permission.getModule().equals(entity.getModule())
                    || !permission.getType().equals(entity.getPermType())
                    || permission.getSort() != (entity.getSort() == null ? 0 : entity.getSort())
                    || (permission.getDescription() != null
                    && !permission.getDescription().equals(entity.getDescription()));
            if (changed) {
                entity.setPermName(permission.getName());
                entity.setPermType(permission.getType());
                entity.setModule(permission.getModule());
                entity.setDescription(permission.getDescription());
                entity.setSort(permission.getSort());
                sysPermissionDao.updateById(entity);
            }
        }
        log.info("权限目录同步完成，共 {} 个权限点", PermissionEnum.all().size());
    }
}
