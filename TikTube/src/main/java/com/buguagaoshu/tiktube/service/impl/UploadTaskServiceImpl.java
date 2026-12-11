package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.buguagaoshu.tiktube.dao.UploadTaskDao;
import com.buguagaoshu.tiktube.entity.UploadTaskEntity;
import com.buguagaoshu.tiktube.service.UploadTaskService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 分片上传会话
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Service("uploadTaskService")
public class UploadTaskServiceImpl extends ServiceImpl<UploadTaskDao, UploadTaskEntity> implements UploadTaskService {

    @Override
    public UploadTaskEntity findByUploadId(String uploadId) {
        if (uploadId == null || uploadId.isEmpty()) {
            return null;
        }
        LambdaQueryWrapper<UploadTaskEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
        return this.getOne(wrapper, false);
    }

    @Override
    public int countUnfinishedByUser(long userId) {
        LambdaQueryWrapper<UploadTaskEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UploadTaskEntity::getUserId, userId);
        wrapper.in(UploadTaskEntity::getStatus,
                UploadTaskEntity.STATUS_UPLOADING, UploadTaskEntity.STATUS_MERGING);
        return (int) this.count(wrapper);
    }

    @Override
    public long sumTodayTotalSizeByUser(long userId) {
        long startOfDay = todayStartMillis();
        LambdaQueryWrapper<UploadTaskEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UploadTaskEntity::getUserId, userId);
        wrapper.ge(UploadTaskEntity::getCreateTime, startOfDay);
        List<UploadTaskEntity> list = this.list(wrapper);
        long sum = 0;
        for (UploadTaskEntity task : list) {
            if (task.getTotalSize() != null) {
                sum += task.getTotalSize();
            }
        }
        return sum;
    }

    /**
     * 用当前时区的自然日起点算配额，避免 UTC/本地不一致导致跨天配额翻倍
     */
    private long todayStartMillis() {
        return java.time.LocalDate.now()
                .atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
    }

    @Override
    public boolean tryMarkMerging(String uploadId) {
        LambdaUpdateWrapper<UploadTaskEntity> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
        // 失败过的会话允许重试，所以 3 也参与抢占；已完成（2）的走幂等返回分支
        wrapper.in(UploadTaskEntity::getStatus,
                UploadTaskEntity.STATUS_UPLOADING, UploadTaskEntity.STATUS_FAILED);
        wrapper.set(UploadTaskEntity::getStatus, UploadTaskEntity.STATUS_MERGING);
        wrapper.set(UploadTaskEntity::getUpdateTime, System.currentTimeMillis());
        return this.update(wrapper);
    }

    @Override
    public boolean markDone(String uploadId, long fileId) {
        LambdaUpdateWrapper<UploadTaskEntity> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
        wrapper.set(UploadTaskEntity::getStatus, UploadTaskEntity.STATUS_DONE);
        wrapper.set(UploadTaskEntity::getFileId, fileId);
        wrapper.set(UploadTaskEntity::getErrorMessage, null);
        wrapper.set(UploadTaskEntity::getUpdateTime, System.currentTimeMillis());
        return this.update(wrapper);
    }

    @Override
    public boolean markFailed(String uploadId, String message) {
        LambdaUpdateWrapper<UploadTaskEntity> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
        wrapper.set(UploadTaskEntity::getStatus, UploadTaskEntity.STATUS_FAILED);
        // 错误原因可能带用户输入（原始文件名等），截断到列宽以内
        wrapper.set(UploadTaskEntity::getErrorMessage,
                message == null ? null : message.substring(0, Math.min(message.length(), 480)));
        wrapper.set(UploadTaskEntity::getUpdateTime, System.currentTimeMillis());
        return this.update(wrapper);
    }

    @Override
    public boolean markAborted(String uploadId) {
        LambdaUpdateWrapper<UploadTaskEntity> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(UploadTaskEntity::getUploadId, uploadId);
        // 只有未完成的会话能被取消，已完成的不能被 abort 抹掉
        wrapper.in(UploadTaskEntity::getStatus,
                UploadTaskEntity.STATUS_UPLOADING, UploadTaskEntity.STATUS_FAILED, UploadTaskEntity.STATUS_MERGING);
        wrapper.set(UploadTaskEntity::getStatus, UploadTaskEntity.STATUS_ABORT);
        wrapper.set(UploadTaskEntity::getUpdateTime, System.currentTimeMillis());
        return this.update(wrapper);
    }

    @Override
    public List<UploadTaskEntity> listStale(long deadline, int limit) {
        LambdaQueryWrapper<UploadTaskEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.le(UploadTaskEntity::getCreateTime, deadline);
        wrapper.in(UploadTaskEntity::getStatus,
                UploadTaskEntity.STATUS_UPLOADING, UploadTaskEntity.STATUS_FAILED, UploadTaskEntity.STATUS_ABORT);
        wrapper.orderByAsc(UploadTaskEntity::getCreateTime);
        wrapper.last("limit " + limit);
        return this.list(wrapper);
    }
}
