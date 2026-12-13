package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;

/**
 * 用户权限解析与权限目录同步
 */
public interface PermissionService {

    /**
     * 当前生效的角色与权限快照（带短时缓存）。未登录或用户ID非法时返回空快照
     */
    UserPermissionSnapshot snapshotOf(Long userId);

    /**
     * 是否拥有指定权限
     */
    boolean hasPermission(Long userId, String code);

    /**
     * 清理单个用户的权限缓存，并通知其他实例
     */
    void evictUser(Long userId);

    /**
     * 清理全部用户的权限缓存，并通知其他实例
     */
    void evictAll();

    /**
     * 只清理本实例缓存。其他实例已经广播过变更时使用，避免反复广播
     */
    void clearLocalCache();

    /**
     * 把代码中的权限目录同步到数据库：新增缺失的权限点，更新名称、模块等展示信息
     */
    void syncCatalog();
}
