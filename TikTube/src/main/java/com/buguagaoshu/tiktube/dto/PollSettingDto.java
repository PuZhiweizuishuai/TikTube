package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 投票的公共设置，评论投票、稿件投票、文本投稿时附带投票共用。
 *
 * <p>业务规则（单选/多选上限、截止时间、选项去重）统一在 PollServiceImpl 校验，
 * 这里只做传输层的基本约束，避免三种入口各写一套。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@Data
public class PollSettingDto {

    @NotBlank(message = "投票问题不能为空")
    @Size(max = 100, message = "投票问题不能超过 100 个字符")
    private String question;

    @NotNull(message = "缺少投票选项")
    @Size(min = 2, max = 8, message = "投票选项需要 2~8 个")
    private List<String> options;

    /** 0 单选，1 多选 */
    private Integer selectionMode = 0;

    /** 多选时最多可选数量；单选固定为 1 */
    private Integer maxChoices = 1;

    /** 截止时间（毫秒时间戳），null 或 0 表示不限时间 */
    private Long endTime;

    /** 0 结果直接可见，1 投票后可见（服务端会把票数清零，而不是只靠前端隐藏） */
    private Integer resultVisibility = 0;
}
