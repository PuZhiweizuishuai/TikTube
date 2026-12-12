package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 投票请求：单选传 1 个选项，多选传 1~maxChoices 个。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@Data
public class PollVoteDto {

    @NotNull(message = "缺少投票 ID")
    private Long id;

    /** 选择的选项 ID 列表 */
    private List<Long> optionIds;

    /** 兼容旧前端的单选字段：optionIds 为空时用它包装成单元素列表 */
    @Deprecated
    private Long votedOptionId;
}
