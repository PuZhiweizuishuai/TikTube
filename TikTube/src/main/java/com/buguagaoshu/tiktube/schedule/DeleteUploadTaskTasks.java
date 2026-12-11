package com.buguagaoshu.tiktube.schedule;

import com.buguagaoshu.tiktube.file.VideoChunkUploadController;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 回收超时的分片上传会话
 *
 * <p>{@code complete} 失败时会刻意保留分片以便重试，所以不能像普通临时文件那样
 * 立刻删；这里按 {@code WebConstant.UPLOAD_TASK_TTL}（24 小时）为界，
 * 把「上传中 / 失败 / 已取消」且一直没再活动的会话连同 {@code data/upload-tmp/{uploadId}} 一起删掉。
 *
 * <p>与 {@link DeleteTempFileTasks}（清 {@code file_table} 里 7 天未使用的文件）互不干扰。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Component
@Slf4j
public class DeleteUploadTaskTasks {

    private final VideoChunkUploadController videoChunkUploadController;

    @Autowired
    public DeleteUploadTaskTasks(VideoChunkUploadController videoChunkUploadController) {
        this.videoChunkUploadController = videoChunkUploadController;
    }

    /**
     * 每 6 小时扫一次，与清理临时文件的任务错开同一时段
     */
    @Scheduled(fixedRate = 21600000)
    public void deleteStaleUploadTasks() {
        int count = videoChunkUploadController.cleanupStaleTasks();
        if (count > 0) {
            log.info("回收了 {} 个超时的分片上传会话", count);
        }
    }
}
