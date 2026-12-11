package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 取消分片上传入参
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class UploadChunkAbortDto {

    @NotBlank(message = "缺少上传会话 ID")
    @Size(max = 64, message = "上传会话 ID 格式错误")
    private String uploadId;
}
