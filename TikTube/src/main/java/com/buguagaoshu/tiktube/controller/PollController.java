package com.buguagaoshu.tiktube.controller;

import com.buguagaoshu.tiktube.dto.ArticlePollCreateDto;
import com.buguagaoshu.tiktube.dto.PollVoteDto;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.service.PollService;
import com.buguagaoshu.tiktube.support.CurrentUserResolver;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.PollView;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 投票接口（只支持稿件级投票）。
 *
 * <p>查询对游客开放（结果按 resultVisibility 由服务端决定是否清零），
 * 但**创建与投票一律要求登录**：/api/poll/** 在 LoginInterceptor 的排除名单里，
 * 所以每个写接口都自己判一次登录态，不能依赖拦截器。
 *
 * <p>评论级投票已下线：评论区不再提供入口，这里也不再暴露创建接口。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@RestController
public class PollController {

    private final PollService pollService;

    private final CurrentUserResolver currentUserResolver;

    public PollController(PollService pollService, CurrentUserResolver currentUserResolver) {
        this.pollService = pollService;
        this.currentUserResolver = currentUserResolver;
    }

    /**
     * 投票：单选传 1 个选项，多选传 1~maxChoices 个。一人一票、投出后不可改。
     */
    @PostMapping("/api/poll/vote")
    public ResponseDetails vote(@Valid @RequestBody PollVoteDto dto, HttpServletRequest request) {
        Long userId = requireLogin(request);
        if (userId == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        List<Long> optionIds = dto.getOptionIds();
        if ((optionIds == null || optionIds.isEmpty()) && dto.getVotedOptionId() != null) {
            // 兼容旧前端的单选请求体
            optionIds = List.of(dto.getVotedOptionId());
        }
        PollView view = pollService.vote(dto.getId(), optionIds, userId);
        if (view == null) {
            return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(),
                    "投票失败：可能已投过票、投票已结束、选项不存在或超出可选数量");
        }
        return ResponseDetails.ok().put("data", view);
    }

    /** 稿件上的投票（游客也能查看，但结果不可见时票数为 0）；没有投票时 data 为 null */
    @GetMapping("/api/poll/article/{articleId}")
    public ResponseDetails articlePoll(@PathVariable Long articleId, HttpServletRequest request) {
        return ResponseDetails.ok().put("data",
                pollService.getArticlePoll(articleId, JwtUtil.getUserIdOrNull(request)));
    }

    /** 稿件作者或管理员为稿件发起投票，一个稿件只能有一个（视频稿件在详情页发起） */
    @PostMapping("/api/poll/article")
    public ResponseDetails createArticlePoll(@Valid @RequestBody ArticlePollCreateDto dto,
                                             HttpServletRequest request) {
        Long userId = requireLogin(request);
        if (userId == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        PollView view = pollService.createArticlePoll(dto.getArticleId(), dto, userId,
                currentUserResolver.isAdmin(request));
        if (view == null) {
            return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(),
                    "发起投票失败：只有稿件作者或管理员可发起，每个稿件仅一个投票，选项需 2~8 个且不重复");
        }
        return ResponseDetails.ok().put("data", view);
    }

    private Long requireLogin(HttpServletRequest request) {
        return JwtUtil.getUserIdOrNull(request);
    }
}
