-- ----------------------------
-- RBAC：角色、权限、角色权限、用户角色
-- ----------------------------

-- 角色表：角色是数据，可动态新增/停用/改权限
CREATE TABLE IF NOT EXISTS `sys_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  `role_code` varchar(64) NOT NULL COMMENT '角色标识（唯一）',
  `role_name` varchar(64) NOT NULL COMMENT '角色名称',
  `description` varchar(255) NULL DEFAULT NULL COMMENT '角色描述',
  `built_in` tinyint NOT NULL DEFAULT 0 COMMENT '是否内置：0 否，1 是（内置角色不可删除、不可改标识）',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态：0 启用，1 停用',
  `create_time` bigint NOT NULL COMMENT '创建时间（毫秒时间戳）',
  `update_time` bigint NOT NULL COMMENT '更新时间（毫秒时间戳）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_sys_role_code`(`role_code`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '角色表' ROW_FORMAT = DYNAMIC;

-- 权限表：权限点由代码目录定义，启动时同步到这里，供角色分配
CREATE TABLE IF NOT EXISTS `sys_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '权限ID',
  `perm_code` varchar(128) NOT NULL COMMENT '权限码，如 admin:user:view',
  `perm_name` varchar(64) NOT NULL COMMENT '权限名称',
  `perm_type` varchar(16) NOT NULL DEFAULT 'API' COMMENT '权限类型：MENU/BUTTON/API',
  `module` varchar(64) NOT NULL COMMENT '所属模块，用于分组展示',
  `description` varchar(255) NULL DEFAULT NULL COMMENT '权限说明',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `built_in` tinyint NOT NULL DEFAULT 1 COMMENT '是否代码内置：0 否，1 是',
  `create_time` bigint NOT NULL COMMENT '创建时间（毫秒时间戳）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_sys_perm_code`(`perm_code`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '权限表' ROW_FORMAT = DYNAMIC;

-- 角色权限关联
CREATE TABLE IF NOT EXISTS `sys_role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `permission_id` bigint NOT NULL COMMENT '权限ID',
  `create_time` bigint NOT NULL COMMENT '创建时间（毫秒时间戳）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_sys_role_permission`(`role_id`, `permission_id`) USING BTREE,
  INDEX `idx_sys_role_permission_permission`(`permission_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '角色权限关联表' ROW_FORMAT = DYNAMIC;

-- 用户角色关联：一个用户可绑定多个角色，权限取并集；expire_time 为空表示永久
CREATE TABLE IF NOT EXISTS `sys_user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `expire_time` bigint NULL DEFAULT NULL COMMENT '角色到期时间（毫秒时间戳），NULL 表示永久',
  `create_time` bigint NOT NULL COMMENT '分配时间（毫秒时间戳）',
  `create_user` bigint NOT NULL DEFAULT 0 COMMENT '分配人ID，0 表示系统',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_sys_user_role`(`user_id`, `role_id`) USING BTREE,
  INDEX `idx_sys_user_role_role`(`role_id`) USING BTREE,
  INDEX `idx_sys_user_role_expire`(`expire_time`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '用户角色关联表' ROW_FORMAT = DYNAMIC;

-- 内置角色
INSERT IGNORE INTO `sys_role`
(`role_code`, `role_name`, `description`, `built_in`, `sort`, `status`, `create_time`, `update_time`)
VALUES
('ROLE_ADMIN', '管理员', '拥有全部权限，内置角色不可删除', 1, 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000),
('ROLE_VIP', 'VIP 用户', '默认拥有前台投稿相关权限，可设置到期时间', 1, 2, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000),
('ROLE_USER', '普通用户', '注册用户的默认基础角色', 1, 99, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000);

-- 存量 user_role 数据迁移：
-- 1）所有已存在的用户先绑定普通用户基础角色，避免原单角色模型迁移后出现「无角色」用户
-- 说明：历史库里的 user_role 可能使用数据库默认排序规则（utf8mb4_0900_ai_ci），
-- 而新表固定为 utf8mb4_general_ci，跨表比较必须显式统一排序规则，否则报 collation 混用错误
INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`, `expire_time`, `create_time`, `create_user`)
SELECT ur.`userid`,
       r.`id`,
       NULL,
       COALESCE(ur.`create_time`, UNIX_TIMESTAMP() * 1000),
       0
FROM `user_role` ur
JOIN `sys_role` r ON r.`role_code` COLLATE utf8mb4_general_ci = 'ROLE_USER' COLLATE utf8mb4_general_ci;

-- 2）再迁移原有角色；VIP 的结束时间转换为角色绑定的到期时间
INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`, `expire_time`, `create_time`, `create_user`)
SELECT ur.`userid`,
       r.`id`,
       CASE WHEN ur.`role` COLLATE utf8mb4_general_ci = 'ROLE_VIP' COLLATE utf8mb4_general_ci
            THEN NULLIF(ur.`vip_stop_time`, 0) ELSE NULL END,
       COALESCE(ur.`create_time`, UNIX_TIMESTAMP() * 1000),
       COALESCE(ur.`modified`, 0)
FROM `user_role` ur
JOIN `sys_role` r ON r.`role_code` COLLATE utf8mb4_general_ci = ur.`role` COLLATE utf8mb4_general_ci;
