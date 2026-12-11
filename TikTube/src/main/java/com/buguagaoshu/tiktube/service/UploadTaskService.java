package com.buguagaoshu.tiktube.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.buguagaoshu.tiktube.entity.UploadTaskEntity;

import java.util.List;

/**
 * 分片上传会话
 *
 * <p>只负责会话记录本身的状态流转与统计，分片目录的读写与合并由
 * {@code VideoChunkUploadController} 承担。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
public interface UploadTaskService extends IService<UploadTaskEntity> {

    /**
     * 按对外会话 ID 查询
     */
    UploadTaskEntity findByUploadId(String uploadId);

    /**
     * 用户当前未完成（上传中 / 合并中）的会话数
     */
    int countUnfinishedByUser(long userId);

    /**
     * 用户当天已创建会话的总字节数（含未完成的），用于每日上传配额
     */
    long sumTodayTotalSizeByUser(long userId);

    /**
     * 「上传中/失败 → 合并中」的条件更新，靠 affectedRows 抢占合并权，
     * 保证 complete 并发调用时只合并一次。
     *
     * @return true 表示当前调用抢到了合并权
     */
    boolean tryMarkMerging(String uploadId);

    /**
     * 合并成功：记录 file_table.id 并置为完成
     */
    boolean markDone(String uploadId, long fileId);

    /**
     * 合并失败：保留分片（便于重试），只记录原因
     */
    boolean markFailed(String uploadId, String message);

    /**
     * 用户主动取消
     */
    boolean markAborted(String uploadId);

    /**
     * 清理用：列出超时的会话（上传中 / 失败 / 已取消）
     */
    List<UploadTaskEntity> listStale(long deadline, int limit);
}
