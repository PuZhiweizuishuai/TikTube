package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Objects;

/**
 * 分片上传会话
 *
 * <p>一次「大文件 → 切片 → 逐片上传 → 合并」的完整生命周期对应一行。
 * 对外只暴露随机的 {@link #uploadId}，任何接口都要再校验 {@link #userId} 归属。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
@TableName("upload_task")
public class UploadTaskEntity {

    public static final int STATUS_UPLOADING = 0;
    public static final int STATUS_MERGING = 1;
    public static final int STATUS_DONE = 2;
    public static final int STATUS_FAILED = 3;
    public static final int STATUS_ABORT = 4;

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 对外会话 ID，随机不可枚举
     */
    private String uploadId;

    private Long userId;

    private String fileOriginalName;

    private String suffixName;

    /**
     * 文件总大小（字节）
     */
    private Long totalSize;

    /**
     * 分片大小（字节）
     */
    private Integer chunkSize;

    private Integer totalChunks;

    /**
     * 已收分片数（冗余计数，以分片目录实际文件为准）
     */
    private Integer receivedChunks;

    /**
     * 可选，整体 SHA-256，用于秒传与完整性校验
     */
    private String fileHash;

    private Integer saveLocation;

    /**
     * {@link #STATUS_UPLOADING} 上传中 / {@link #STATUS_MERGING} 合并中 /
     * {@link #STATUS_DONE} 完成 / {@link #STATUS_FAILED} 失败 / {@link #STATUS_ABORT} 已取消
     */
    private Integer status;

    private String errorMessage;

    /**
     * 合并完成后写入的 file_table.id，供 complete 幂等重放
     */
    private Long fileId;

    private Long createTime;

    private Long updateTime;

    public Integer getStatus() {
        return Objects.requireNonNullElse(this.status, STATUS_UPLOADING);
    }

    public Integer getSaveLocation() {
        return Objects.requireNonNullElse(this.saveLocation, 0);
    }
}
