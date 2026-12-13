-- ----------------------------
-- 个人资料图片上传权限：头像 + 个人主页顶部图片
-- 普通用户默认开启；管理员后续可在「角色权限」里关闭
-- ----------------------------

-- 权限点由代码目录同步，这里先写入一条占位定义，保证下面的授权在空库升级时也能建立关联；
-- 应用启动时 PermissionServiceImpl.syncCatalog 会按代码中的定义覆盖名称、模块与排序
INSERT IGNORE INTO `sys_permission`
(`perm_code`, `perm_name`, `perm_type`, `module`, `description`, `sort`, `built_in`, `create_time`)
VALUES
('upload:profile', '个人资料图片上传', 'API', '前台能力',
 '上传头像与个人主页顶部图片，普通用户默认开启', 904, 1, UNIX_TIMESTAMP() * 1000);

-- 普通用户默认拥有个人资料图片上传权限
INSERT IGNORE INTO `sys_role_permission` (`role_id`, `permission_id`, `create_time`)
SELECT r.`id`,
       p.`id`,
       UNIX_TIMESTAMP() * 1000
FROM `sys_role` r
JOIN `sys_permission` p
  ON p.`perm_code` COLLATE utf8mb4_general_ci = 'upload:profile' COLLATE utf8mb4_general_ci
WHERE r.`role_code` COLLATE utf8mb4_general_ci = 'ROLE_USER' COLLATE utf8mb4_general_ci;
