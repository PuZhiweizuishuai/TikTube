-- ===========================================================================
-- 稿件投票 / 评论增强 的数据库增量（2026-12-12）
--
-- 本脚本完全幂等：DDL 存在性全部用 information_schema 判断后再动态执行，
-- 已经跑过 2026-12-11 的 upgrade-2026-12-11-comment-top-poll.sql 也可以直接再跑一次。
--
-- 为什么要改索引：原先 poll 只有 uk_poll_comment(comment_id)，
-- 稿件级投票用 comment_id = 0 表示，多个稿件的投票会互相撞唯一键。
-- 改为 uk_poll_target(article_id, comment_id) 后：
--   - 一个稿件一个投票：article_id 相同 + comment_id = 0
--   - 一条评论一个投票：article_id 相同 + comment_id = 评论 ID
-- 两者互不干扰，fillPolls 仍按 comment_id IN (...) 只查评论投票。
-- ===========================================================================

-- 1. comment.is_top（置顶标记，仅一级评论有效）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'comment'
                 AND column_name = 'is_top'),
        'SELECT 1',
        'ALTER TABLE `comment` ADD COLUMN `is_top` int NOT NULL DEFAULT 0 COMMENT ''是否置顶【0 否， 1 是】仅一级评论有效'''
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 三张投票表（已存在时 IF NOT EXISTS 不会改动数据与索引）
CREATE TABLE IF NOT EXISTS `poll` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment_id` bigint NOT NULL DEFAULT 0 COMMENT '投票挂载的评论ID；0 表示挂在稿件本身',
  `article_id` bigint NOT NULL COMMENT '所属稿件ID',
  `user_id` bigint NOT NULL COMMENT '发起人ID',
  `question` varchar(255) NOT NULL COMMENT '投票问题',
  `status` int NOT NULL DEFAULT 0 COMMENT '【0 进行中， 1 已结束】',
  `end_time` bigint NULL DEFAULT NULL COMMENT '结束时间（毫秒时间戳，NULL 表示不限）',
  `create_time` bigint NOT NULL COMMENT '创建时间（毫秒时间戳）',
  PRIMARY KEY (`id`),
  INDEX `idx_poll_article`(`article_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票（稿件/评论）' ROW_FORMAT = DYNAMIC;

CREATE TABLE IF NOT EXISTS `poll_option` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `poll_id` bigint NOT NULL COMMENT '所属投票ID',
  `content` varchar(255) NOT NULL COMMENT '选项文本',
  `sort` int NOT NULL DEFAULT 0 COMMENT '选项顺序，越小越靠前',
  PRIMARY KEY (`id`),
  INDEX `idx_poll_option_poll`(`poll_id`, `sort`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票选项' ROW_FORMAT = DYNAMIC;

CREATE TABLE IF NOT EXISTS `poll_vote` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `poll_id` bigint NOT NULL COMMENT '所属投票ID',
  `option_id` bigint NOT NULL COMMENT '选择的选项ID',
  `user_id` bigint NOT NULL COMMENT '投票人ID',
  `create_time` bigint NOT NULL COMMENT '投票时间（毫秒时间戳）',
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_poll_vote_user`(`poll_id`, `user_id`),
  INDEX `idx_poll_vote_option`(`option_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票记录' ROW_FORMAT = DYNAMIC;

-- 3. 删掉旧的单列唯一索引（存在才删）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'poll'
                 AND index_name = 'uk_poll_comment'),
        'ALTER TABLE `poll` DROP INDEX `uk_poll_comment`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. 加新的二元组唯一索引（不存在才加）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'poll'
                 AND index_name = 'uk_poll_target'),
        'SELECT 1',
        'ALTER TABLE `poll` ADD UNIQUE INDEX `uk_poll_target`(`article_id`, `comment_id`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. 补 idx_poll_article（旧表若漏建）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'poll'
                 AND index_name = 'idx_poll_article'),
        'SELECT 1',
        'ALTER TABLE `poll` ADD INDEX `idx_poll_article`(`article_id`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 校验：SHOW INDEX FROM `poll`; 应能看到 uk_poll_target(article_id, comment_id)
--       与 uk_poll_vote_user(poll_id, user_id)，且不再有 uk_poll_comment。
