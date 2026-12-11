package com.buguagaoshu.tiktube.vo;

import lombok.Data;

import java.util.List;

/**
 * 评论上挂的投票视图（给评论列表用）
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class PollView {

    private Long id;

    private Long commentId;

    private String question;

    /**
     * 【0 进行中， 1 已结束】
     */
    private Integer status;

    private Long endTime;

    private Integer totalVotes;

    /**
     * 当前用户投的选项；未登录/未投票为 null
     */
    private Long votedOptionId;

    private List<Option> options;

    @Data
    public static class Option {
        private Long id;
        private String content;
        private Integer count;
        /** 票数占比 0~100 的整数，前端直接画进度条 */
        private Integer percent;
    }
}
