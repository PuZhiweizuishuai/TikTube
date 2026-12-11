package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发起评论投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class PollCreateDto {

    @NotNull(message = "缺少评论 ID")
    private Long commentId;

    @NotBlank(message = "投票问题不能为空")
    @Size(max = 100, message = "投票问题不能超过 100 个字符")
    private String question;

    @NotNull(message = "缺少投票选项")
    @Size(min = 2, max = 8, message = "投票选项需要 2~8 个")
    private List<String> options;
}
