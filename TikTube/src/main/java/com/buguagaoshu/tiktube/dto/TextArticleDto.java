package com.buguagaoshu.tiktube.dto;

import com.buguagaoshu.tiktube.entity.ArticleTextEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @create 2025-05-26
 */
@Data
public class TextArticleDto implements ArticleDraft {
    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 101, message = "标签长度不能超过 100 个字符。")
    private String title;


    private String imgUrl;


    private Long imageId;



    @Size(max = 1001, message = "简介长度不能超过 1000 个字符。")
    private String describe;


    @NotNull(message = "分区不能为空")
    private Integer category;


    @NotNull(message = "至少要有一个标签")
    @Size(min = 1, max = 6, message = "标签数量必须在 1 到 6 个之间")
    private List<@NotBlank(message = "标签不能为空") @Size(max = 30, message = "单个标签不能超过 30 个字符") String> tag;

    @Size(max = 3)
    @NotNull(message = "正文不能为空")
    private List<ArticleTextEntity> textList;

    /**
     * 文本稿件发布时可顺带创建投票（可选）。视频稿件不走这里，
     * 仍由作者在详情页用 /api/poll/article 发起。
     */
    @Valid
    private PollSettingDto poll;
}
