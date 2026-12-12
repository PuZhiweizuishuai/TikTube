package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 稿件作者为稿件发起投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticlePollCreateDto extends PollSettingDto {

    @NotNull(message = "缺少稿件 ID")
    private Long articleId;
}
