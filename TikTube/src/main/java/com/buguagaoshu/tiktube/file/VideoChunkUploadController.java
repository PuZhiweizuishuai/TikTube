package com.buguagaoshu.tiktube.file;

import com.buguagaoshu.tiktube.config.WebConfig;
import com.buguagaoshu.tiktube.config.WebConstant;
import com.buguagaoshu.tiktube.dto.UploadChunkAbortDto;
import com.buguagaoshu.tiktube.dto.UploadChunkCompleteDto;
import com.buguagaoshu.tiktube.dto.UploadChunkInitDto;
import com.buguagaoshu.tiktube.entity.FileTableEntity;
import com.buguagaoshu.tiktube.entity.UploadTaskEntity;
import com.buguagaoshu.tiktube.enums.FileTypeEnum;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.buguagaoshu.tiktube.repository.APICurrentLimitingRepository;
import com.buguagaoshu.tiktube.repository.FileRepository;
import com.buguagaoshu.tiktube.service.FileTableService;
import com.buguagaoshu.tiktube.service.UploadTaskService;
import com.buguagaoshu.tiktube.support.RequirePermission;
import com.buguagaoshu.tiktube.utils.FileUtils;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 视频分片上传
 *
 * <p>大文件被前端切成若干片逐片提交到这里，服务端在本地拼回完整文件后再走
 * 「解析视频信息 → 落存储 → 写文件表」的老链路。接口契约见
 * {@code docs/项目分析与改进方案.md} 第二节：
 * <pre>
 * POST /api/upload/video/init              创建会话（hash 命中则秒传）
 * GET  /api/upload/video/status/{uploadId} 查询已收分片
 * POST /api/upload/video/chunk             上传单个分片（幂等，同 index 覆盖）
 * POST /api/upload/video/complete          校验齐全 → 合并 → 解析 → 落存储 → 写库
 * POST /api/upload/video/abort             取消并清理分片
 * </pre>
 *
 * <p>几个不能改的设计约束：
 * <ul>
 *   <li><b>临时分片目录必须在 {@code FileTypeEnum.ROOT}（"file"）之外</b>。
 *       {@code GET /api/upload/file/{date}/{filename}} 在登录白名单里，匿名可读，
 *       分片一旦放进 {@code file/tmp/xxx} 就会被 {@code /api/upload/file/tmp/xxx} 直接下载走。
 *       因此这里放在 {@code data/upload-tmp/{uploadId}/}。</li>
 *   <li><b>每个接口都要校验 {@code user_id} 归属</b>，不能只信 uploadId。</li>
 *   <li>{@code complete} 用条件更新抢占合并权，并把合并结果记回 {@code upload_task.file_id}，
 *       重复调用只合并一次、只写一条 file_table。</li>
 * </ul>
 *
 * <p>旧的单请求通道 {@code POST /api/upload/video} 保持可用（小文件、老前端、灰度回退）。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Slf4j
@RestController
public class VideoChunkUploadController {

    /**
     * 分片临时目录。<b>不要放进 {@link FileTypeEnum#ROOT}</b>，理由见类注释。
     */
    private static final String UPLOAD_TMP_ROOT = "data/upload-tmp";

    /** 上传会话 ID 只由服务端生成（UUID 去掉横线），这里只做格式校验防路径穿越 */
    private static final Pattern UPLOAD_ID_PATTERN = Pattern.compile("^[a-f0-9]{32}$");

    private static final Pattern HASH_PATTERN = Pattern.compile("^[a-fA-F0-9]{64}$");

    private static final int DEFAULT_CHUNK_SIZE = 8 * 1024 * 1024;
    private static final int MIN_CHUNK_SIZE = 1024 * 1024;
    private static final int MAX_CHUNK_SIZE = 32 * 1024 * 1024;

    /** 单文件总大小上限：2GB，分片数上限按默认 8MB 分片推得 512 片以内 */
    private static final long MAX_TOTAL_SIZE = 2L * 1024 * 1024 * 1024;
    private static final int MAX_TOTAL_CHUNKS = 512;

    /** 单用户并发未完成会话数上限 */
    private static final int MAX_ACTIVE_TASKS_PER_USER = 3;

    /** 单用户每日上传总量配额 */
    private static final long DAILY_QUOTA_BYTES = 20L * 1024 * 1024 * 1024;

    private static final int MERGE_BUFFER_SIZE = 1024 * 1024;

    /**
     * 同一会话的「写分片 / 合并 / 清理」互斥。
     * 分片落在本地磁盘，天然是单机语义，一把进程内锁就够；不用它的话，
     * complete 正在合并时又来一个 chunk 写入，拼出来的文件就是坏的。
     */
    private final Map<String, Object> sessionLocks = new ConcurrentHashMap<>();

    private final UploadTaskService uploadTaskService;

    private final FileRepository fileRepository;

    private final FileTableService fileTableService;

    private final APICurrentLimitingRepository apiCurrentLimitingRepository;

    @Autowired
    public VideoChunkUploadController(UploadTaskService uploadTaskService,
                                      FileRepository fileRepository,
                                      FileTableService fileTableService,
                                      APICurrentLimitingRepository apiCurrentLimitingRepository) {
        this.uploadTaskService = uploadTaskService;
        this.fileRepository = fileRepository;
        this.fileTableService = fileTableService;
        this.apiCurrentLimitingRepository = apiCurrentLimitingRepository;
    }

    /* ------------------------------------------------ init ------------------------------------------------ */

    @PostMapping("/api/upload/video/init")
    @RequirePermission({"upload:file", "post:video"})
    public ResponseDetails init(@Valid @RequestBody UploadChunkInitDto dto, HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        if (userId < 0) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        // 只对「创建会话」限流：chunk 一秒要发好几个分片，套 10 秒 1 次的窗口会直接没法用
        if (!apiCurrentLimitingRepository.hasVisit(WebConstant.SIMPLE_CURRENT_LIMITING_TYPE_UPLOAD_INIT, userId)) {
            return ResponseDetails.ok(ReturnCodeEnum.COUNT_LIMIT.getCode(), "上传太频繁，请稍后再试");
        }

        String filename = dto.getFilename() == null ? "" : dto.getFilename().trim();
        String suffix = FileTypeEnum.getFileSuffix(filename);
        if (suffix.isEmpty() || FileTypeEnum.getFileType(suffix) != FileTypeEnum.VIDEO) {
            return dataError("上传文件格式不正确，需要视频格式");
        }
        long size = dto.getSize();
        if (size <= 0 || size > MAX_TOTAL_SIZE) {
            return dataError("文件大小必须在 1 字节到 2GB 之间");
        }

        int chunkSize = dto.getChunkSize() == null ? DEFAULT_CHUNK_SIZE : dto.getChunkSize();
        if (chunkSize < MIN_CHUNK_SIZE) {
            chunkSize = MIN_CHUNK_SIZE;
        } else if (chunkSize > MAX_CHUNK_SIZE) {
            chunkSize = MAX_CHUNK_SIZE;
        }
        int totalChunks = (int) ((size + chunkSize - 1L) / chunkSize);
        if (totalChunks < 1 || totalChunks > MAX_TOTAL_CHUNKS) {
            return dataError("分片数量不合法，请调大分片大小后重试");
        }

        String hash = normalizeHash(dto.getHash());
        if (dto.getHash() != null && !dto.getHash().isEmpty() && hash == null) {
            return dataError("文件指纹格式错误，需要 64 位十六进制 SHA-256");
        }

        // 秒传：指纹命中已有视频时直接复用，跳过整个上传过程
        if (hash != null) {
            ResponseDetails instant = tryInstantUpload(userId, hash, size, filename, suffix);
            if (instant != null) {
                return instant;
            }
        }

        if (uploadTaskService.countUnfinishedByUser(userId) >= MAX_ACTIVE_TASKS_PER_USER) {
            return dataError("同时进行的上传任务不能超过 " + MAX_ACTIVE_TASKS_PER_USER + " 个，请先完成或取消现有任务");
        }
        long todayUsed = uploadTaskService.sumTodayTotalSizeByUser(userId);
        if (todayUsed + size > DAILY_QUOTA_BYTES) {
            return dataError("今日上传总量已达上限（" + (DAILY_QUOTA_BYTES >> 30) + "GB），请明天再试");
        }

        UploadTaskEntity task = new UploadTaskEntity();
        task.setUploadId(newUploadId());
        task.setUserId(userId);
        task.setFileOriginalName(filename);
        task.setSuffixName(suffix);
        task.setTotalSize(size);
        task.setChunkSize(chunkSize);
        task.setTotalChunks(totalChunks);
        task.setReceivedChunks(0);
        task.setFileHash(hash);
        task.setSaveLocation(WebConfig.FILE_SAVE_LOCATION);
        task.setStatus(UploadTaskEntity.STATUS_UPLOADING);
        long now = System.currentTimeMillis();
        task.setCreateTime(now);
        task.setUpdateTime(now);
        if (!uploadTaskService.save(task)) {
            return ResponseDetails.ok(ReturnCodeEnum.SYSTEM_ERROR);
        }
        // 先建目录，后面写分片就不用每次判断
        try {
            Files.createDirectories(chunkDir(task.getUploadId()));
        } catch (IOException e) {
            uploadTaskService.removeById(task.getId());
            log.error("创建分片临时目录失败: {}", task.getUploadId(), e);
            return ResponseDetails.ok(ReturnCodeEnum.SYSTEM_ERROR);
        }

        return ResponseDetails.ok()
                .put("uploadId", task.getUploadId())
                .put("chunkSize", chunkSize)
                .put("totalChunks", totalChunks)
                .put("uploadedChunks", List.of())
                .put("instant", false);
    }

    /* ------------------------------------------------ status ------------------------------------------------ */

    @GetMapping("/api/upload/video/status/{uploadId}")
    @RequirePermission({"upload:file", "post:video"})
    public ResponseDetails status(@PathVariable("uploadId") String uploadId, HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        if (userId < 0) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        UploadTaskEntity task = findOwnTask(uploadId, userId);
        if (task == null) {
            return dataError("上传会话不存在或已过期");
        }
        return ResponseDetails.ok()
                .put("uploadId", task.getUploadId())
                .put("totalChunks", task.getTotalChunks())
                .put("chunkSize", task.getChunkSize())
                .put("totalSize", task.getTotalSize())
                .put("uploadedChunks", receivedChunkIndexes(task))
                // 任务状态与响应信封的 status 字段（200=成功）重名，
                // 直接叫 status 会把信封状态覆盖掉，前端就再也判不出成功与否
                .put("taskStatus", task.getStatus());
    }

    /* ------------------------------------------------ chunk ------------------------------------------------ */

    @PostMapping("/api/upload/video/chunk")
    @RequirePermission({"upload:file", "post:video"})
    public ResponseDetails chunk(@RequestParam("uploadId") String uploadId,
                                 @RequestParam("index") int index,
                                 @RequestParam("chunk") MultipartFile chunk,
                                 HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        if (userId < 0) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        UploadTaskEntity task = findOwnTask(uploadId, userId);
        if (task == null) {
            return dataError("上传会话不存在或已过期");
        }
        if (task.getStatus() != UploadTaskEntity.STATUS_UPLOADING) {
            return dataError("该上传会话当前状态不允许写入分片");
        }
        if (index < 0 || index >= task.getTotalChunks()) {
            return dataError("分片序号超出范围");
        }
        if (chunk == null || chunk.isEmpty()) {
            return dataError("分片内容为空");
        }
        if (chunk.getSize() > MAX_CHUNK_SIZE) {
            return dataError("单个分片不能超过 " + (MAX_CHUNK_SIZE >> 20) + "MB");
        }
        // 除最后一片外大小必须与会话声明的分片大小一致，合并阶段才能逐片核对
        long expected = expectedChunkSize(task, index);
        if (chunk.getSize() != expected) {
            return dataError("分片大小不符：期望 " + expected + " 字节，实际 " + chunk.getSize() + " 字节");
        }

        Object lock = lockOf(uploadId);
        synchronized (lock) {
            try {
                // 状态校验放进锁内：complete 抢到合并权后状态会变成 MERGING，
                // 如果这里还在锁外读旧状态，就可能在合并过程中又改写某个分片
                UploadTaskEntity latest = uploadTaskService.findByUploadId(uploadId);
                if (latest == null || latest.getStatus() != UploadTaskEntity.STATUS_UPLOADING) {
                    return dataError("该上传会话当前状态不允许写入分片");
                }
                Path target = chunkDir(uploadId).resolve(String.valueOf(index));
                // 幂等：同 index 重复上传直接覆盖，不会重复落盘
                try (InputStream in = chunk.getInputStream();
                     OutputStream out = Files.newOutputStream(target,
                             StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                    in.transferTo(out);
                }
                // 实际收到多少片以目录里的文件为准，计数列只是冗余
                int received = receivedChunkIndexes(latest).size();
                LambdaUpdateWrapper<UploadTaskEntity> wrapper = new LambdaUpdateWrapper<>();
                wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
                wrapper.set(UploadTaskEntity::getReceivedChunks, received);
                wrapper.set(UploadTaskEntity::getUpdateTime, System.currentTimeMillis());
                uploadTaskService.update(wrapper);
                return ResponseDetails.ok()
                        .put("index", index)
                        .put("received", true)
                        .put("receivedChunks", received);
            } catch (Exception e) {
                log.error("保存分片失败，uploadId: {}, index: {}", uploadId, index, e);
                return ResponseDetails.ok(ReturnCodeEnum.SYSTEM_ERROR.getCode(), "分片保存失败，请重试");
            }
        }
    }

    /* ------------------------------------------------ complete ------------------------------------------------ */

    @PostMapping("/api/upload/video/complete")
    @RequirePermission({"upload:file", "post:video"})
    public ResponseDetails complete(@Valid @RequestBody UploadChunkCompleteDto dto, HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        if (userId < 0) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        UploadTaskEntity task = findOwnTask(dto.getUploadId(), userId);
        if (task == null) {
            return dataError("上传会话不存在或已过期");
        }

        // 幂等：已经合并成功过，直接把上次的结果吐回去，不再合并一次
        if (task.getStatus() == UploadTaskEntity.STATUS_DONE) {
            return finishedResponse(task);
        }
        if (task.getStatus() == UploadTaskEntity.STATUS_ABORT) {
            return dataError("上传已取消");
        }

        String hash = normalizeHash(dto.getHash());
        if (dto.getHash() != null && !dto.getHash().isEmpty() && hash == null) {
            return dataError("文件指纹格式错误，需要 64 位十六进制 SHA-256");
        }

        Object lock = lockOf(dto.getUploadId());
        synchronized (lock) {
            // 条件更新抢合并权：只有把状态推到 MERGING 的那个请求才真正合并。
            // 放在锁内是为了和写分片彻底互斥，避免合并到一半某个分片被改写。
            if (!uploadTaskService.tryMarkMerging(dto.getUploadId())) {
                UploadTaskEntity latest = uploadTaskService.findByUploadId(dto.getUploadId());
                if (latest != null && latest.getStatus() == UploadTaskEntity.STATUS_DONE) {
                    return finishedResponse(latest);
                }
                return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(),
                        "文件正在合并中，请稍后再试");
            }

            Path merged = null;
            try {
                String expectHash = hash != null ? hash : task.getFileHash();
                merged = mergeChunks(task, expectHash);

                FileTableEntity saved = fileRepository.videoFileSaveFromLocal(
                        merged, task.getSuffixName(), task.getFileOriginalName(), userId, task.getFileHash());
                if (saved == null) {
                    uploadTaskService.markFailed(dto.getUploadId(), "文件解析或入库失败，请检查视频格式后重试");
                    return dataError("文件解析或入库失败，请检查视频格式后重试");
                }
                uploadTaskService.markDone(dto.getUploadId(), saved.getId());
                // 入库成功后再删临时目录；失败要留着分片以便重试
                deleteQuietly(chunkDir(dto.getUploadId()));
                return ResponseDetails.ok().put("data", List.of(saved));
            } catch (Exception e) {
                String message = e.getMessage() == null ? "合并失败，请重试" : e.getMessage();
                log.error("分片合并失败，uploadId: {}", dto.getUploadId(), e);
                uploadTaskService.markFailed(dto.getUploadId(), message);
                return dataError(message);
            } finally {
                // mergeChunks 产出的临时文件在 storeLocalFile 里已经被 move 走；
                // 走到这里说明它还在（合并后失败），删掉避免和分片一起占两份磁盘
                if (merged != null) {
                    deleteQuietly(merged);
                }
            }
        }
    }

    /* ------------------------------------------------ abort ------------------------------------------------ */

    @PostMapping("/api/upload/video/abort")
    @RequirePermission({"upload:file", "post:video"})
    public ResponseDetails abort(@Valid @RequestBody UploadChunkAbortDto dto, HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        if (userId < 0) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        UploadTaskEntity task = findOwnTask(dto.getUploadId(), userId);
        if (task == null) {
            // 会话已经不在了，对调用方来说效果等同于取消成功
            return ResponseDetails.ok().put("ok", true);
        }
        Object lock = lockOf(dto.getUploadId());
        synchronized (lock) {
            uploadTaskService.markAborted(dto.getUploadId());
            deleteQuietly(chunkDir(dto.getUploadId()));
            return ResponseDetails.ok().put("ok", true);
        }
    }

    /* ------------------------------------------------ 清理入口 ------------------------------------------------ */

    /**
     * 供定时任务调用：回收超时会话及其临时目录
     *
     * @return 本次回收的会话数
     */
    public int cleanupStaleTasks() {
        long deadline = System.currentTimeMillis() - WebConstant.UPLOAD_TASK_TTL;
        List<UploadTaskEntity> stale = uploadTaskService.listStale(deadline, 200);
        int count = 0;
        for (UploadTaskEntity task : stale) {
            Object lock = lockOf(task.getUploadId());
            synchronized (lock) {
                // 24 小时内又活动过的（刚被续传）不删
                UploadTaskEntity latest = uploadTaskService.findByUploadId(task.getUploadId());
                if (latest == null) {
                    continue;
                }
                if (latest.getUpdateTime() != null && latest.getUpdateTime() > deadline) {
                    continue;
                }
                if (latest.getStatus() == UploadTaskEntity.STATUS_MERGING
                        || latest.getStatus() == UploadTaskEntity.STATUS_DONE) {
                    continue;
                }
                deleteQuietly(chunkDir(task.getUploadId()));
                uploadTaskService.removeById(latest.getId());
                count++;
            }
        }
        return count;
    }

    /* ------------------------------------------------ 内部实现 ------------------------------------------------ */

    /**
     * 秒传命中时，给当前用户复制出一份属于他自己的文件记录。
     *
     * <p>不能直接把命中的那条 {@code file_table} 返回给用户：稿件关联走的是
     * {@code file_table.article_id} 单值列，两个稿件共享一行会导致归属校验互相踩；
     * 而且清理任务按行回收物理文件，共享字节会让另一行变成悬空引用。
     * 因此这里在存储层复制一份（本地优先用硬链接，同盘零拷贝；跨盘/OSS 不支持秒传，直接走正常上传）。
     *
     * @return 命中并复制成功返回响应体；未命中或无法复制返回 null（调用方继续走正常上传）
     */
    private ResponseDetails tryInstantUpload(long userId, String hash, long size, String originalName, String suffix) {
        FileTableEntity source = fileTableService.findVideoByHash(hash, size);
        if (source == null) {
            return null;
        }
        // 只对本地存储做秒传复制；OSS 要先下载再上传，得不偿失
        if (source.getSaveLocation() != null && source.getSaveLocation() != 0) {
            return null;
        }
        String sourceRelative = localRelativePath(source.getFileUrl());
        if (sourceRelative == null) {
            return null;
        }
        int saveLocation = WebConfig.FILE_SAVE_LOCATION;
        if (saveLocation != 0) {
            return null;
        }
        String path = FileTypeEnum.filePath();
        String filename = FileTypeEnum.newFilename(suffix);
        Path target = Paths.get(path, filename);
        try {
            Path sourcePath = fileRepository.load(sourceRelative);
            Files.createDirectories(target.getParent());
            try {
                Files.createLink(target, sourcePath);
            } catch (Exception e) {
                // 跨分区 / 文件系统不支持硬链接时降级为复制
                Files.copy(sourcePath, target);
            }
        } catch (Exception e) {
            log.warn("秒传复制文件失败，回退到正常上传: {}", e.toString());
            deleteQuietly(target);
            return null;
        }

        FileTableEntity copy = FileUtils.createFileTableEntity(filename, suffix, path, size,
                originalName, userId, FileTypeEnum.VIDEO.getCode(), saveLocation);
        // 视频元信息是文件本身的属性，直接搬过来，省掉一次 FFmpeg 解析
        copy.setDuration(source.getDuration());
        copy.setHeight(source.getHeight());
        copy.setWidth(source.getWidth());
        copy.setPixelsNumber(source.getPixelsNumber());
        copy.setFrameRate(source.getFrameRate());
        copy.setInfo(source.getInfo());
        copy.setFileHash(hash);
        if (!fileTableService.save(copy)) {
            deleteQuietly(target);
            return ResponseDetails.ok(ReturnCodeEnum.SYSTEM_ERROR);
        }
        log.info("用户 {} 秒传命中文件指纹 {}，已复制为 {}", userId, hash, filename);
        return ResponseDetails.ok()
                .put("instant", true)
                .put("data", List.of(copy));
    }

    /**
     * 按 index 顺序把分片拼成完整文件，边拼边算 SHA-256。
     *
     * <p>逐片校验「存在 + 大小符合预期」，最后再核对总大小与（可选的）指纹，
     * 任何一项不符都抛异常，不会留下半成品进存储。
     */
    private Path mergeChunks(UploadTaskEntity task, String expectHash) throws IOException, NoSuchAlgorithmException {
        Path dir = chunkDir(task.getUploadId());
        Path merged = dir.resolve("merged" + task.getSuffixName());
        int total = task.getTotalChunks();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long written = 0;

        try (FileChannel out = FileChannel.open(merged,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[MERGE_BUFFER_SIZE];
            for (int i = 0; i < total; i++) {
                Path chunkPath = dir.resolve(String.valueOf(i));
                if (!Files.isRegularFile(chunkPath)) {
                    throw new IOException("缺少分片 " + i + "，请补传后重试");
                }
                long expected = expectedChunkSize(task, i);
                long actual = Files.size(chunkPath);
                if (actual != expected) {
                    throw new IOException("分片 " + i + " 大小不符：期望 " + expected + " 字节，实际 " + actual + " 字节");
                }
                try (InputStream in = Files.newInputStream(chunkPath)) {
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        digest.update(buffer, 0, n);
                        out.write(ByteBuffer.wrap(buffer, 0, n));
                        written += n;
                    }
                }
            }
        }

        if (written != task.getTotalSize()) {
            throw new IOException("合并后大小不符：期望 " + task.getTotalSize() + " 字节，实际 " + written + " 字节");
        }
        String hash = HexFormat.of().formatHex(digest.digest());
        String expect = expectHash != null ? expectHash : task.getFileHash();
        if (expect != null && !expect.equalsIgnoreCase(hash)) {
            throw new IOException("文件指纹校验失败，分片可能已损坏，请重新上传");
        }
        return merged;
    }

    private ResponseDetails finishedResponse(UploadTaskEntity task) {
        if (task.getFileId() == null) {
            return dataError("上传会话状态异常，请重新上传");
        }
        FileTableEntity file = fileTableService.getById(task.getFileId());
        if (file == null) {
            return dataError("上传结果已不存在，请重新上传");
        }
        return ResponseDetails.ok().put("data", List.of(file));
    }

    /**
     * 只认自己名下的会话：uploadId 是随机的，但拿到别人的 uploadId 也不能动他的分片
     */
    private UploadTaskEntity findOwnTask(String uploadId, long userId) {
        if (uploadId == null || !UPLOAD_ID_PATTERN.matcher(uploadId).matches()) {
            return null;
        }
        UploadTaskEntity task = uploadTaskService.findByUploadId(uploadId);
        if (task == null || task.getUserId() == null || task.getUserId() != userId) {
            return null;
        }
        return task;
    }

    /**
     * 分片目录实际收到了哪些序号。以目录为准而不是计数列：
     * 计数列在「同 index 覆盖」时会重复累加，只有文件才是事实。
     */
    private List<Integer> receivedChunkIndexes(UploadTaskEntity task) {
        Set<Integer> result = new LinkedHashSet<>();
        Path dir = chunkDir(task.getUploadId());
        if (!Files.isDirectory(dir)) {
            return new ArrayList<>(result);
        }
        int total = task.getTotalChunks() == null ? 0 : task.getTotalChunks();
        for (int i = 0; i < total; i++) {
            if (Files.isRegularFile(dir.resolve(String.valueOf(i)))) {
                result.add(i);
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * 除最后一片外，每片大小必须等于会话声明的 chunkSize；
     * 最后一片 = 总大小 - 前面所有片的大小。
     */
    private long expectedChunkSize(UploadTaskEntity task, int index) {
        int totalChunks = task.getTotalChunks();
        long chunkSize = task.getChunkSize();
        if (index < totalChunks - 1) {
            return chunkSize;
        }
        return task.getTotalSize() - chunkSize * (totalChunks - 1L);
    }

    private Path chunkDir(String uploadId) {
        return Paths.get(UPLOAD_TMP_ROOT, uploadId);
    }

    private Object lockOf(String uploadId) {
        // computeIfAbsent 的 lambda 不分配新对象，多次调用拿到同一把锁
        return sessionLocks.computeIfAbsent(uploadId, k -> new Object());
    }

    private String newUploadId() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }

    private String normalizeHash(String hash) {
        if (hash == null || hash.isEmpty()) {
            return null;
        }
        return HASH_PATTERN.matcher(hash).matches() ? hash.toLowerCase() : null;
    }

    /**
     * {@code /api/upload/{date}/{filename}} 形式的本地地址转成相对 {@code file/} 的路径，
     * 供 {@code fileRepository.load} 解析。不是本地地址时返回 null。
     */
    private String localRelativePath(String fileUrl) {
        if (fileUrl == null) {
            return null;
        }
        String prefix = "/api/upload/" + FileTypeEnum.ROOT + "/";
        if (!fileUrl.startsWith(prefix)) {
            return null;
        }
        String relative = fileUrl.substring(prefix.length());
        return FileUtils.isSafeRelativePath(relative) ? relative : null;
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            if (Files.isDirectory(path)) {
                try (var stream = Files.walk(path)) {
                    stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                            // 清理失败不致命，下次定时任务还会再扫
                        }
                    });
                }
            } else {
                Files.deleteIfExists(path);
            }
        } catch (Exception e) {
            log.warn("清理临时文件失败: {}，原因: {}", path, e.toString());
        }
    }

    private ResponseDetails dataError(String message) {
        return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(), message);
    }
}
