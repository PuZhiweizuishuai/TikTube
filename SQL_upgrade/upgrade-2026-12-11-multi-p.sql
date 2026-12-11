-- 多 P 稿件 / 播放列表（2026-12-11）
-- 已有库执行这一份即可，新库直接用 tik_tube.sql 建表已包含。
-- MySQL 的 DDL 不是幂等的，重复执行会报 Duplicate column name，先按下面的语句确认存在性：
--   SHOW COLUMNS FROM `article` LIKE 'video_count';
--   SHOW COLUMNS FROM `file_table` LIKE 'sort';

-- ----------------------------
-- 1. article：多 P 数量
-- ----------------------------
ALTER TABLE `article`
  ADD COLUMN `video_count` int NOT NULL DEFAULT 1 COMMENT '多 P 数量（视频分 P / 播放列表长度），单 P 为 1' AFTER `frame_rate`;

-- ----------------------------
-- 2. file_table：分 P 顺序
-- ----------------------------
-- 同一稿件内视频的 P 序（从 0 开始）；封面等非视频文件固定 0。
-- 列表查询按 (sort, id) 排序，保证分 P 列表顺序稳定。
ALTER TABLE `file_table`
  ADD COLUMN `sort` int NOT NULL DEFAULT 0 COMMENT '多 P 顺序（同一稿件内视频的分 P 序号，从 0 开始）' AFTER `save_location`;
