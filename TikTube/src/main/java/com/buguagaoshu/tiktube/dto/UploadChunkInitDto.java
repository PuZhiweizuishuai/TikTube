package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分片上传会话创建入参
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class UploadChunkInitDto {

    /**
     * 原始文件名，用于回显与后缀白名单校验
     */
    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名过长")
    private String filename;

    /**
     * 文件总大小（字节）
     */
    @NotNull(message = "缺少文件大小")
    @Min(value = 1, message = "文件大小必须大于 0")
    private Long size;

    /**
     * 期望的分片大小，服务端会钳到 [1MB, 32MB]，默认 8MB
     */
    private Integer chunkSize;

    /**
     * 可选，文件整体 SHA-256（64 位十六进制），命中已有文件时直接秒传
     */
    @Size(max = 64, message = "文件指纹格式错误")
    private String hash;
}
