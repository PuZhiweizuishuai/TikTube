package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.vo.CommentWithUserVo;
import com.buguagaoshu.tiktube.vo.PollView;

import java.util.List;

/**
 * 评论投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
public interface PollService {

    /**
     * 给一批评论补上投票信息（一次批量查询，不做循环单查）
     *
     * @param comments 评论列表，直接回填 poll 字段
     * @param userId   当前登录用户 ID，未登录传 null（用于标记已投选项）
     */
    void fillPolls(List<CommentWithUserVo> comments, Long userId);

    /**
     * 发起投票（投票挂在自己发的一级评论上）
     *
     * @return 成功返回投票视图，失败返回 null
     */
    PollView createPoll(Long commentId, String question, List<String> options, long userId);

    /**
     * 投票
     *
     * @return 投票后的最新视图；参数非法/无权/重复投票返回 null
     */
    PollView vote(Long pollId, Long optionId, long userId);
}
