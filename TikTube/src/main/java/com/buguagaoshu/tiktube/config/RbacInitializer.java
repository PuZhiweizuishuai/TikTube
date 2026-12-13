package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.service.RoleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * RBAC 启动初始化。
 *
 * <p>权限点以代码为准：启动时同步进 sys_permission，补齐缺失的内置角色与默认授权。
 * 这样新增权限点只需要改 {@link com.buguagaoshu.tiktube.enums.PermissionEnum}，
 * 不需要再维护一份手工 SQL。
 */
@Slf4j
@Component
@Order(0)
public class RbacInitializer implements CommandLineRunner {

    private final PermissionService permissionService;

    private final RoleService roleService;

    @Autowired
    public RbacInitializer(PermissionService permissionService, RoleService roleService) {
        this.permissionService = permissionService;
        this.roleService = roleService;
    }

    @Override
    public void run(String... args) {
        permissionService.syncCatalog();
        roleService.ensureBuiltInRolesAndDefaults();
        permissionService.evictAll();
        log.info("RBAC 初始化完成");
    }
}
