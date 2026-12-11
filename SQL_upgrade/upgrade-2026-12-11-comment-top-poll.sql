-- 评论置顶 / 投票（2026-12-11）
-- 已有库执行这一份即可，新库直接用 tik_tube.sql 建表已包含。
-- MySQL 的 DDL 不是幂等的，重复执行会报 Duplicate key name / Duplicate column name，先按下面的语句确认存在性：
--   SHOW COLUMNS FROM `comment` LIKE 'is_top';
--   SHOW TABLES LIKE 'poll';

-- ----------------------------
-- 1. comment：置顶标记
-- ----------------------------
ALTER TABLE `comment`
  ADD COLUMN `is_top` int NOT NULL DEFAULT 0 COMMENT '是否置顶【0 否， 1 是】仅一级评论有效' AFTER `ai_examine_id`;

-- ----------------------------
-- 2. 投票三张表
-- ----------------------------
-- 投票挂在一级评论上（评论就是「投票帖」），不单独建投票页
CREATE TABLE `poll` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment_id` bigint NOT NULL COMMENT '发起投票的一级评论ID（投票挂在评论上，随评论一起展示）',
  `article_id` bigint NOT NULL COMMENT '所属稿件ID',
  `user_id` bigint NOT NULL COMMENT '发起人ID',
  `question` varchar(255) NOT NULL COMMENT '投票问题',
  `status` int NOT NULL DEFAULT 0 COMMENT '【0 进行中， 1 已结束】',
  `end_time` bigint NULL DEFAULT NULL COMMENT '结束时间（毫秒时间戳，NULL 表示不限）',
  `create_time` bigint NOT NULL COMMENT '创建时间（毫秒时间戳）',
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_poll_comment`(`comment_id`),
  INDEX `idx_poll_article`(`article_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '评论投票' ROW_FORMAT = DYNAMIC;

CREATE TABLE `poll_option` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `poll_id` bigint NOT NULL COMMENT '所属投票ID',
  `content` varchar(255) NOT NULL COMMENT '选项文本',
  `sort` int NOT NULL DEFAULT 0 COMMENT '选项顺序，越小越靠前',
  PRIMARY KEY (`id`),
  INDEX `idx_poll_option_poll`(`poll_id`, `sort`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票选项' ROW_FORMAT = DYNAMIC;

CREATE TABLE `poll_vote` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `poll_id` bigint NOT NULL COMMENT '所属投票ID',
  `option_id` bigint NOT NULL COMMENT '选择的选项ID',
  `user_id` bigint NOT NULL COMMENT '投票人ID',
  `create_time` bigint NOT NULL COMMENT '投票时间（毫秒时间戳）',
  PRIMARY KEY (`id`),
  -- 一人一票：同一投票下同一用户只能有一条记录
  UNIQUE INDEX `uk_poll_vote_user`(`poll_id`, `user_id`),
  INDEX `idx_poll_vote_option`(`option_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '投票记录' ROW_FORMAT = DYNAMIC;
