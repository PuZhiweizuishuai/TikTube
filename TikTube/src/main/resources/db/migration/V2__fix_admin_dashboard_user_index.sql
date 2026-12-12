-- ============================================================
-- 管理后台「数据概览」按天统计新注册用户
--
-- 历史建表脚本把 idx_user_create_time 误加在 oss_config 上，
-- 这里以幂等方式纠正：user 补索引，oss_config 上的无用索引删除。
-- 已按 SQL_upgrade/upgrade-2026-11-13-admin-dashboard-index.sql 升级过的库
-- 执行本脚本不会产生任何变更。
-- ============================================================

-- 1. user.create_time 索引（不存在才加）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'user'
                 AND index_name = 'idx_user_create_time'),
        'SELECT 1',
        'ALTER TABLE `user` ADD INDEX `idx_user_create_time`(`create_time`) USING BTREE'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. oss_config 上误建的索引（存在才删）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'oss_config'
                 AND index_name = 'idx_user_create_time'),
        'ALTER TABLE `oss_config` DROP INDEX `idx_user_create_time`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
