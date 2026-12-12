-- ===========================================================================
-- 投票增强：单选/多选、最多可选数、截止时间、结果可见性（2026-12-12）
--
-- 完全幂等：所有列/索引变更都用 information_schema 判断后动态执行，可重复运行。
--
-- 变更点：
--   1. poll 增加 selection_mode / max_choices / result_visibility
--   2. 新增 poll_ballot：一个用户在一个投票里只有一张选票，
--      (poll_id, user_id) 唯一键是「一人一票」的最终保证（多选也只算 1 人）
--   3. poll_vote 增加 ballot_id，唯一键从 (poll_id, user_id) 换成
--      (ballot_id, option_id)：一张选票可以选多个选项，但不能重复选同一个选项
--
-- 注意：本脚本假定 poll_vote 里没有旧格式的选票（ballot_id = 0）。
-- 本次变更前投票功能尚未产生数据；若已有数据，需先人工迁移或清理，
-- 否则新建唯一索引会因 ballot_id 全为 0 而冲突。
-- ===========================================================================

-- 1. poll 的三个配置列
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'poll'
                 AND column_name = 'selection_mode'),
        'SELECT 1',
        'ALTER TABLE `poll` ADD COLUMN `selection_mode` tinyint NOT NULL DEFAULT 0 COMMENT ''0 单选，1 多选'''
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'poll'
                 AND column_name = 'max_choices'),
        'SELECT 1',
        'ALTER TABLE `poll` ADD COLUMN `max_choices` int NOT NULL DEFAULT 1 COMMENT ''多选时最多可选数量；单选固定 1'''
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'poll'
                 AND column_name = 'result_visibility'),
        'SELECT 1',
        'ALTER TABLE `poll` ADD COLUMN `result_visibility` tinyint NOT NULL DEFAULT 0 COMMENT ''0 直接可见，1 投票后可见'''
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 选票表
CREATE TABLE IF NOT EXISTS `poll_ballot` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `poll_id` bigint NOT NULL COMMENT '所属投票ID',
  `user_id` bigint NOT NULL COMMENT '投票人ID',
  `create_time` bigint NOT NULL COMMENT '投票时间（毫秒时间戳）',
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_poll_ballot_user`(`poll_id`, `user_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票选票（一人一票）' ROW_FORMAT = DYNAMIC;

-- 3. poll_vote 加 ballot_id
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'poll_vote'
                 AND column_name = 'ballot_id'),
        'SELECT 1',
        'ALTER TABLE `poll_vote` ADD COLUMN `ballot_id` bigint NOT NULL DEFAULT 0 COMMENT ''所属选票ID'''
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4. 删掉旧的一人一票唯一键（它挡住了多选）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'poll_vote'
                 AND index_name = 'uk_poll_vote_user'),
        'ALTER TABLE `poll_vote` DROP INDEX `uk_poll_vote_user`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5. 新唯一键：一张选票下同一个选项只能出现一次
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'poll_vote'
                 AND index_name = 'uk_poll_vote_ballot_option'),
        'SELECT 1',
        'ALTER TABLE `poll_vote` ADD UNIQUE INDEX `uk_poll_vote_ballot_option`(`ballot_id`, `option_id`)'
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6. 按用户查已投选项的辅助索引
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'poll_vote'
                 AND index_name = 'idx_poll_vote_poll_user'),
        'SELECT 1',
        'ALTER TABLE `poll_vote` ADD INDEX `idx_poll_vote_poll_user`(`poll_id`, `user_id`)'
    );
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 校验：
--   SHOW COLUMNS FROM `poll` LIKE 'selection_mode';
--   SHOW INDEX FROM `poll_vote`;  -- 应有 uk_poll_vote_ballot_option，无 uk_poll_vote_user
--   SHOW TABLES LIKE 'poll_ballot';
