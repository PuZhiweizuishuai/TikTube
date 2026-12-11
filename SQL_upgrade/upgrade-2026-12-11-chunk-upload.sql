-- 分片上传（2026-12-11）
-- 已有库执行这一份即可，新库直接用 tik_tube.sql 建表已包含。
-- MySQL 的 DDL 不是幂等的，重复执行会报 Duplicate key name / Duplicate column name，先按下面的语句确认存在性：
--   SHOW TABLES LIKE 'upload_task';
--   SHOW COLUMNS FROM `file_table` LIKE 'file_hash';

-- ----------------------------
-- 1. 分片上传会话表
-- ----------------------------
-- 对外只暴露随机不可枚举的 upload_id，所有接口都校验 user_id 归属，
-- 不要只信 upload_id（否则拿到别人的会话 ID 就能续写/合并对方的分片）。
CREATE TABLE `upload_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `upload_id` varchar(64) NOT NULL COMMENT '对外会话 ID（随机不可枚举）',
  `user_id` bigint NOT NULL,
  `file_original_name` varchar(255) NOT NULL,
  `suffix_name` varchar(32) NOT NULL,
  `total_size` bigint NOT NULL COMMENT '文件总大小（字节）',
  `chunk_size` int NOT NULL,
  `total_chunks` int NOT NULL,
  `received_chunks` int NOT NULL DEFAULT 0 COMMENT '已收分片数（冗余计数，以分片目录实际文件为准）',
  `file_hash` varchar(64) NULL COMMENT '可选，整体 SHA-256，用于秒传与完整性校验',
  `save_location` int NOT NULL DEFAULT 0,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0 上传中 1 合并中 2 完成 3 失败 4 已取消',
  `error_message` varchar(500) NULL,
  `file_id` bigint NULL COMMENT '合并完成后写入的 file_table.id，供 complete 幂等重放',
  `create_time` bigint NOT NULL,
  `update_time` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_upload_id`(`upload_id`),
  INDEX `idx_upload_user_status`(`user_id`, `status`),
  INDEX `idx_upload_create_time`(`create_time`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '分片上传会话' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- 2. file_table 增加文件指纹
-- ----------------------------
-- 秒传与去重：init 阶段按 (file_hash) 命中已有文件则直接返回，不再传输。
-- 与 vo/VideoInfo.md5 那个从未被赋值的死字段无关，这里是服务端合并时实算的 SHA-256。
ALTER TABLE `file_table`
  ADD COLUMN `file_hash` varchar(64) NULL COMMENT '文件 SHA-256，用于秒传与去重' AFTER `suffix_name`,
  ADD INDEX `idx_file_hash`(`file_hash`) USING BTREE;
