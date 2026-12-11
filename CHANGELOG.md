# 更新日志

## 2026-12-11

新增视频分片上传：会话表 `upload_task` 记录分片进度与文件指纹，接口 `POST /api/upload/video/init`、`GET /api/upload/video/status/{uploadId}`、`POST /api/upload/video/chunk`、`POST /api/upload/video/complete`、`POST /api/upload/video/abort`，超过保留期的会话由 `DeleteUploadTaskTasks` 定时清理。`complete` 用条件更新抢占合并权，重复调用只合并一次、只写一条 `file_table`；合并前逐片核对大小，同一会话的写分片/合并/清理互斥。前端 `utils/chunk-upload.js` 计算 SHA-256 指纹支持秒传与刷新后续传（失败重试 3 次），FilePond 上传走自定义 process

新增投稿草稿暂存：前端 `composables/useDraft.js` 按「用户 + 投稿类型 + 草稿 ID」分层存 `localStorage`，表单字段与段落结构存 meta、正文交给 Vditor 自带 cache，段落缓存 key 用稳定 uid（重排/删除不错位）；草稿带版本号与 30 天有效期，加密段落只存类型不存密码；视频投稿表单复用同一套草稿

新增多 P 稿件：`article` 表增加 `video_count`，分 P 即同一稿件下多条 `file_table` 记录按 `sort` 排序；前端支持分 P 列表、切 P、`?p=`（1 基，越界回退第一 P）刷新定位与自动连播；修正视频编辑页删除分 P 的错误接口（改调 `/api/studio/article/delete`）

评论新增置顶：`comment.is_top` 与 `POST /api/comment/top`，仅稿件作者或管理员可切换，评论列表 `ORDER BY is_top DESC` 置于其它排序条件之前；置顶徽章与置顶按钮按角色显示

评论新增 @提及：新增通知类型 `MENTION(4)`，评论入库时解析 `@用户名`（最多 5 人、跳过自己、仅在评论可见时发送）并给被提及用户发通知；前端把正文里的 @用户名 渲染为站内搜索链接，通知中心新增「提及我的」类型

修正二级评论编辑器表情按钮无效：`VditorComment.vue` 里定义了 emoji 映射表却从未传给 Vditor，补上 `hint.emojiPath` / `hint.emoji` 后工具栏表情可正常插入

评论新增投票：新增 `poll` / `poll_option` / `poll_vote` 三张表与 `PollController`（发起、投票）；投票挂在一级评论上，一条评论一个投票、2~8 个不重复选项、`poll_vote(poll_id, user_id)` 唯一索引保证一人一票，票数与占比由服务端计算；前端 `CommentPoll.vue` 提供选项投票、结果进度条与发起对话框

修正弹幕列表只返回 10 条、AI 删除后稿件评论计数不回退等缺陷

数据库变更见 `SQL_upgrade/upgrade-2026-12-11-comment-top-poll.sql`，`tik_tube.sql` 已同步

## 2026-10-22

图形验证码的键从 HttpSession ID 改为服务端下发的随机不透明 ID（`COOKIE-VERIFY-KEY`，HttpOnly Cookie 回传，前端无需任何改动）。此前键是各实例自己的会话 ID，多实例部署时「取图片」和「提交表单」落到不同实例就必然验不过，即使验证码本身存在 Redis 里也一样；现在键跟着浏览器走，开启 `open-redis` 后验证码天然跨实例。浏览器没带回键时提示「验证码已失效，请刷新验证码后重试」，不再笼统报验证码错误

对象存储配置纳入跨实例版本同步（`cache:version:oss`）：后台增删改 OSS 配置后，其他实例在一个轮询间隔内重建 S3 客户端并更新落盘位置，不再继续把文件写进旧桶、把错误位置写进数据库；重建改为先构建新表再整体替换，消除并发上传读到空表的窗口，`WebConfig.FILE_SAVE_LOCATION` 加 volatile 保证上传线程立刻可见

忘记密码接口去掉从未使用的 sessionId 参数

开启 `open-redis` 后启动阶段会先 PING 一次 Redis，连不上直接启动失败并在报错里说明如何退回单机模式；此前是静默回退内存，多实例下限流与播放去重等效放宽 N 倍、验证码与两步验证退回单实例语义，且没有任何可见信号

两步验证的待验证登录状态与待确认密钥写入 Redis 失败时直接报错，不再下发一个注定验不过的凭证（此前界面上只会看到「登录信息已过期」，与真实原因对不上）

AI 审核队列改为有界（1000 条），队列满时条目留在库里待审；新增每 5 分钟一次的恢复扫描，把卡在待审且从未被 AI 审核过的评论/弹幕捞回队列，覆盖进程重启丢队列的情况，多实例下用 Redis 上的 NX 锁保证同一批只被一个实例捞走；AI 审核失败会在条目上留下说明文字，避免被恢复扫描反复重试；删除从未接入的 pub/sub 频道配置项

AI token 配额判断叠加「已取走但还没落库」的 in-flight 量，消除落库途中的超支窗口

视频标签倒排索引退出跨实例版本同步：它是纯派生数据、各实例每两小时本来就会各自重建，广播它只会让管理员一次手动刷新触发所有实例同时做上万行的全表投影扫描

站点设置缓存的原始配置与脱敏副本改为同一次原子替换；内存模式下验证码条目按 TTL 过期，不再随会话一直存活

## 2026-10-19

优化后端缓存配置，开启 `open-redis` 后缓存不再是只有当前进程内存一份，支持多实例部署

两步验证的待确认密钥与待验证登录改为直接存 Redis（`totp:setup:{userId}`、`totp:challenge:{id}`，有效期与验证次数上限不变），此前在多实例下「A 实例发起、B 实例确认」会直接丢失，导致开启/关闭两步验证与 TOTP 登录失败；两类状态的写入改为 MULTI/EXEC 整键覆盖，避免其他实例读到只有一半字段的记录，TTL 向上取整，删除失败不再影响验证结果

热门榜、视频标签倒排索引、分类、站点设置、AI 配置、广告这 6 份快照缓存改为「Redis 版本号 + 各实例本地副本」：写入方刷完快照把版本号发到 Redis（`cache:version:*`），其他实例轮询到新版本就回源数据库重建自己那一份，默认跨实例生效延迟 15 秒

版本号使用 Redis `INCR` 自增而不是各实例的时间戳，避免机器时钟不一致；同步任务按「版本与本机已应用版本不同」触发重建，首次轮询、Redis 重启后计数归零也能正确同步。定时任务（热门榜、广告、标签索引）只重建本实例快照、不再广播，避免多实例互相触发把定时计算放大数倍

AI 配置的保存、修改、删除与广告的保存、修改都会广播版本号；AI 配置为空与广告查询结果为空时清空本地缓存，不再保留旧数据。其他实例同步站点设置后会一并重新初始化邮件服务，与启动加载行为一致

上述快照缓存的读路径仍然只读内存，不会因为开启 Redis 在每个请求上多出网络往返；AI 配置（含 apiKey）与倒排索引内容也不会写进 Redis

`PlayRecordBuffer` 与 `VideoCatalogCache` 保持内存实现：前者靠 `play_recording` 唯一索引与幂等 upsert 天然支持多实例，后者是常驻内存的打分索引，Redis 化是性能倒退

新增 `RedisRepository.isReachable()`，开启 `open-redis` 但 Redis 实际连不上时在启动阶段判定并整体回退内存实现；此前 `isAvailable()` 只判断模板是否注入，会选中 Redis 实现后每次缓存操作静默失败

新增配置项 `tiktube.cache-sync-interval-millis`（默认 15000，快照缓存版本号轮询间隔）

`CategoryService` 新增 `refreshCache()`，`WebConfig.dataLoader` 与 `CategoryServiceImpl` 改用同一段分类加载逻辑；删除 `RedisConfig` 中无人使用的 `@EnableCaching` 与 `RedisCacheManager`（项目未使用 Spring Cache 注解）

## 2026-10-14

完成收藏夹功能，收藏稿件时可选择归入哪个收藏夹

`favorites_label` 表新增 `is_public`（是否公开）与 `is_default`（是否默认收藏夹）字段，提供升级脚本 `SQL_upgrade/tik_tube_upgrade_20261014_favorites_label.sql`（为存量用户补建默认收藏夹并迁移未归组收藏）

稿件页（视频/文章）点收藏弹出收藏夹选择框，可选择已有收藏夹或就地新建（支持设为公开），未指定时归入默认收藏夹；已收藏再点直接取消收藏

新增收藏夹后端接口：`/api/favorites/label/list|save|update|delete` 管理与按收藏夹筛选我的收藏；默认收藏夹不可删除，删除收藏夹时其中收藏自动移入默认收藏夹

收藏夹可设为公开，公开收藏夹及其收藏内容以游客可访问接口（`/api/favorites/label/public/**`）在用户首页新增的「收藏夹」页签中展示

「我的收藏」页新增收藏夹侧栏：按收藏夹筛选、新建、重命名、公开设置与删除；收藏卡片显示所属收藏夹

## 2026-10-13 v1.4.0

完成文章页标签分类展示

重构后台网站配置模块（WebSetting 统一迁移为 WebConfig）

新增 `package-linux-x86_64.sh` 打包脚本，部署目标为 Linux x86_64

## 2026-10-13

基本完成创作者中心

新增创作者统计数据模块，支持总览、按日趋势、按稿件与分区维度统计

投稿页重构，新增封面上传面板与上传组件拆分

## 2026-10-12

优化文章列表显示风格，评论区适配夜间模式

重构视频推荐算法与热门算法，新增排序索引优化查询性能

优化缓存策略

前端 UI 对齐新版 YouTube 主页风格

后端代码结构优化

## 2026-10-11

依赖升级，修复对象存储切换错误

后端安全性优化：新增 TOTP 登录挑战缓存、限流与计数逻辑重构、SQL 过滤与 AES 工具加固

前端代码结构与功能优化

## 2026-02-26

升级至 Spring Boot 4

更新 ip2region 离线库（ip2region_v4.xdb）

修复 SQL 错误

## 2025-06-02 v1.3.0

完成文章投稿功能

支持文本稿件多段落上传、文章分类展示与修改

加密稿件增加密码输入次数限制

新增 `SQL_upgrade` 目录，提供存量数据库升级脚本

## 2025-05-29

新增 `article_text` 表，用来保存文章内容

## 2025-05-21

`opinion_table` 表新增 `appeal_status` 字段，用来记录申诉处理状态 

## 2025-05-18

`ai_config` 表新增 `max_tokens` 字段，限制大模型 token 使用

避免在使用第三方提供的 AI 大模型时超出计费

## 2025-05-17

实现 AI 内容审核

新增：`ai_config` 表保存大模型配置

评论表与弹幕表增加以下三个字段

  `ai_examine_message` 
  `ai_examine_token` 
  `ai_examine_id` 

用来保存 AI 审核结果

优化评论卡片显示效果


## 2025-05-14

增加可选配置 Redis 缓存

当 open-redis 选项为 true 时，将使用 Redis 缓存

默认为 false，使用系统缓存

## 2025-05-10

新增系统信息展示

优化部分界面布局

## 2025-05-07

新增 `opinion_table` 表

实现举报与意见反馈功能

修复已知 BUG

## 2025-05-05  v1.2.0

统一后台管理 UI 设计风格

完成新版网页配置

新增邮件通知系统


## 2025-05-03 

新增 advertisement_table 表，用来保存广告与公告数据

完成公告、广告、贴片广告功能

新增 web_config 表，为重构网站设置功能做准备

修复前端已知 BUG

## 2025-05-01 v1.1.0 beta

file_table 表增加 save_location 字段，用来区分存储位置

增加 oss_config 表，用来保存对象存储配置

user 表增加 `otp`、`status` 、`block_end_time` 、`otp_secret` 、`otp_recovery` 用于实现 TOTP 两步认证，账户封禁功能

其它已知 BUG 修复

细节参见代码提交 commit

## 2025-04-20 V1.0.0 beta

发布 V1.0.0 beta 版本

实现除数据分析外全部功能

已经基本可用

## 2025-04-13

修改项目名称为 TikTube，规避风险

## 2025-04-08

favorites_table 表新增 favorites_label_id 字段，用来关联收藏夹

## 2025-04-05

实现前端自动截图，移除后端自动截图功能

## 2022-10-29

修复网站简介与MySQL关键词冲突的BUG

## 2022-10-05

完成分区页面开发

## 2022-08-26

基本完成评论系统

## 2022-08-17 

新增播放记录时间戳