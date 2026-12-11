package com.buguagaoshu.tiktube.controller;

import com.buguagaoshu.tiktube.dto.PollCreateDto;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.service.PollService;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.PollView;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评论投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@RestController
public class PollController {

    private final PollService pollService;

    public PollController(PollService pollService) {
        this.pollService = pollService;
    }

    /**
     * 发起投票（挂在自己发的一级评论上，一条评论只能发一个投票）
     */
    @PostMapping("/api/poll")
    public ResponseDetails create(@Valid @RequestBody PollCreateDto dto, HttpServletRequest request) {
        Long userId = JwtUtil.getUserIdOrNull(request);
        if (userId == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        PollView view = pollService.createPoll(dto.getCommentId(), dto.getQuestion(), dto.getOptions(), userId);
        if (view == null) {
            return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(),
                    "发起投票失败：请确认这是你自己的一级评论，且选项为 2~8 个不重复内容");
        }
        return ResponseDetails.ok().put("data", view);
    }

    /**
     * 投票（一人一票，重复投返回错误）
     */
    @PostMapping("/api/poll/vote")
    public ResponseDetails vote(@RequestBody PollView voteDto, HttpServletRequest request) {
        Long userId = JwtUtil.getUserIdOrNull(request);
        if (userId == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        PollView view = pollService.vote(voteDto.getId(), voteDto.getVotedOptionId(), userId);
        if (view == null) {
            return ResponseDetails.ok(ReturnCodeEnum.DATA_VALID_EXCEPTION.getCode(),
                    "投票失败：可能已投过票、投票已结束或选项不存在");
        }
        return ResponseDetails.ok().put("data", view);
    }
}
