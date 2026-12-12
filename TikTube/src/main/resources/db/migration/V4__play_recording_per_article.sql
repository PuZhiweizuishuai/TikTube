-- ============================================================
-- 播放记录改为「同一稿件只保留一条」
--
-- 多 P 投稿上线后，同一稿件的每个分 P 各写一行历史记录，历史记录里同一个
-- 稿件会重复出现很多次。新逻辑按 (user_id, article_id) 幂等 upsert：
-- 同一稿件重复观看只更新最后观看的分 P（video_id）、进度（video_time）
-- 与 update_time，与 B 站历史记录一致。
-- 这里把唯一索引从 (user_id, article_id, video_id) 换成 (user_id, article_id)，
-- 并先清理未登录观看的脏行与同一稿件的多 P 历史行。
-- 已经手工执行 SQL_upgrade/upgrade-2026-12-12-play-recording-per-article.sql
-- 的库执行本脚本不会产生任何变更。
-- ============================================================

-- 1. 未登录观看留下的脏行（user_id = -1）会占住稿件的唯一键
DELETE FROM play_recording WHERE user_id <= 0;

-- 2. 同一 (用户, 稿件) 只保留最近一次观看：先删观看时间更早的行
DELETE pr FROM play_recording pr
INNER JOIN (
  SELECT user_id, article_id, MAX(update_time) AS keep_update_time
  FROM play_recording
  GROUP BY user_id, article_id
  HAVING COUNT(*) > 1
) d ON pr.user_id = d.user_id AND pr.article_id = d.article_id
WHERE pr.update_time < d.keep_update_time;

-- 3. 仍然并列的（update_time 相同），按 id 保留最大的一行
DELETE pr FROM play_recording pr
INNER JOIN (
  SELECT user_id, article_id, MAX(id) AS keep_id
  FROM play_recording
  GROUP BY user_id, article_id
  HAVING COUNT(*) > 1
) d ON pr.user_id = d.user_id AND pr.article_id = d.article_id
WHERE pr.id <> d.keep_id;

-- 4. 旧的 (用户, 稿件, 分P) 唯一索引（存在才删）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'play_recording'
                 AND index_name = 'uk_play_user_article_video'),
        'ALTER TABLE `play_recording` DROP INDEX `uk_play_user_article_video`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. 新的 (用户, 稿件) 唯一索引（不存在才加）
SET @ddl = IF(
        EXISTS(SELECT 1 FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'play_recording'
                 AND index_name = 'uk_play_user_article'),
        'SELECT 1',
        'ALTER TABLE `play_recording` ADD UNIQUE INDEX `uk_play_user_article`(`user_id`, `article_id`) USING BTREE'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 6. 列注释同步（video_id 现在表示最后观看的分 P）
--    早期库的 video_id 可能可空，先把空值补成 0，避免 MODIFY NOT NULL 失败
UPDATE play_recording SET video_id = 0 WHERE video_id IS NULL;
ALTER TABLE `play_recording`
  MODIFY COLUMN `video_id` bigint NOT NULL COMMENT '最后观看的分P文件ID';
