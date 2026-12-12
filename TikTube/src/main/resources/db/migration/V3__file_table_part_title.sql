-- ============================================================
-- 分 P 自定义标题（播放列表显示名）
--
-- 投稿时用户可以为每个分 P 单独命名，播放列表优先展示该标题；
-- 为空时前端回退到原始文件名（去扩展名）。
-- 用 information_schema 判断列是否存在，重复执行不会报错：
-- 已经手工升级过的库执行本脚本不产生任何变更。
-- ============================================================

SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'file_table'
                 AND column_name = 'title'),
        'SELECT 1',
        'ALTER TABLE `file_table` ADD COLUMN `title` varchar(100) NULL DEFAULT NULL COMMENT ''分 P 自定义标题（播放列表显示名），为空时回退到原始文件名'' AFTER `file_original_name`'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
