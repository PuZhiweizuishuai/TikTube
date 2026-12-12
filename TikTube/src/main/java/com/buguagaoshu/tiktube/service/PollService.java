package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.dto.PollSettingDto;
import com.buguagaoshu.tiktube.vo.PollView;

import java.util.List;

/**
 * 投票服务（只支持稿件级投票）
 *
 * <p>投票统一挂在稿件上（{@code poll.comment_id = 0}）。评论级投票已下线：
 * 评论区不再提供发起入口，接口也不再受理，避免同一话题的投票散落在评论里。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
public interface PollService {

    /**
     * 在稿件上发起投票。稿件详情页与「文本投稿时附带投票」共用这一入口，
     * 只有稿件作者或管理员可发起，一个稿件最多一个。
     *
     * @param admin 当前请求者是否管理员（管理员可以给别人的稿件发起）
     */
    PollView createArticlePoll(Long articleId, PollSettingDto setting, long userId, boolean admin);

    /**
     * 投票：单选传 1 个选项，多选传 1~maxChoices 个。一人一票，投出后不可改。
     *
     * @return 投票后的最新视图；参数非法/已投过/已截止返回 null
     */
    PollView vote(Long pollId, List<Long> optionIds, long userId);

    /**
     * 稿件上的投票（游客可查看，但结果按 resultVisibility 由服务端决定是否清零）。
     *
     * @param userId 当前登录用户，未登录传 null
     * @return 投票视图；稿件没有投票时返回 null
     */
    PollView getArticlePoll(Long articleId, Long userId);
}
