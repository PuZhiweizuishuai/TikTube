package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分片上传合并入参
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class UploadChunkCompleteDto {

    @NotBlank(message = "缺少上传会话 ID")
    @Size(max = 64, message = "上传会话 ID 格式错误")
    private String uploadId;

    /**
     * 可选，文件整体 SHA-256；与 init 时传的一致时会做完整性校验
     */
    @Size(max = 64, message = "文件指纹格式错误")
    private String hash;
}
