package com.buguagaoshu.tiktube.vo;

import lombok.Data;

import java.util.List;

/**
 * 投票视图（评论投票 / 稿件投票共用）。
 *
 * <p>所有展示规则都由服务端给出，前端不做权限判断：
 * <ul>
 *     <li>showResults = false 时 count / percent / totalVotes 已被清零，
 *         避免「投票后可见」被绕过前端直接读接口拿走结果；</li>
 *     <li>canVote 综合登录态、是否已投、是否已截止；</li>
 *     <li>多选时各选项百分比以参与人数为分母，合计可能超过 100%（业内通行口径）。</li>
 * </ul>
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
public class PollView {

    private Long id;

    private Long commentId;

    private Long articleId;

    private String question;

    /** 【0 进行中， 1 已结束】 */
    private Integer status;

    /** 0 单选，1 多选 */
    private Integer selectionMode;

    /** 多选时最多可选数量；单选固定 1 */
    private Integer maxChoices;

    /** 0 结果直接可见，1 投票后可见 */
    private Integer resultVisibility;

    /** 截止时间（毫秒时间戳，0 表示不限） */
    private Long endTime;

    /** 参与人数（一人一票，多选也只算 1）；结果不可见时为 0 */
    private Integer totalVotes;

    /** 当前登录用户是否已投票 */
    private Boolean voted;

    /** 当前登录用户是否可以投票 */
    private Boolean canVote;

    /** 是否展示票数与占比（由服务端按 resultVisibility / voted / closed 决定） */
    private Boolean showResults;

    /** 当前用户选择的选项 ID；未登录或未投票为空数组 */
    private List<Long> myOptionIds;

    private List<Option> options;

    @Data
    public static class Option {
        private Long id;
        private String content;
        /** 被选次数；结果不可见时为 0 */
        private Integer count;
        /** 以参与人数为分母的百分比，0~100；结果不可见时为 0 */
        private Integer percent;
    }
}
