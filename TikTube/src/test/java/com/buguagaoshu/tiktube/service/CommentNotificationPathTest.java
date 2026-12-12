package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.config.WebConstant;
import com.buguagaoshu.tiktube.entity.CommentEntity;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.TypeCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 回归保护：开启评论审核的站点上，评论是「审核通过时才可见」，
 * 回复通知与 @提及通知必须在这个时点一起补发。
 *
 * <p>此前 ExamineService 审核通过只调用了 send()，@提及通知永远发不出来；
 * 现在三条路径（免审核入库 / 人工审核 / AI 审核）统一走 notifyWhenVisible。
 */
class CommentNotificationPathTest {

    private static final long COMMENT_ID = 56L;

    private CommentService commentService;
    private ExamineService examineService;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        commentService = mock(CommentService.class);
        examineService = new ExamineService(
                mock(ArticleService.class), commentService, mock(DanmakuService.class));
        request = new MockHttpServletRequest();
        // JwtUtil.getUserId 在日志里会读 session，避免抛 UserNotLoginException
        request.getSession().setAttribute(WebConstant.USER_ID, 1L);
    }

    private CommentEntity pending() {
        CommentEntity stored = new CommentEntity();
        stored.setId(COMMENT_ID);
        stored.setStatus(TypeCode.EXAM);
        stored.setType(1);
        stored.setArticleId(18L);
        stored.setUserId(1L);
        return stored;
    }

    private CommentEntity decision(int status) {
        CommentEntity decision = new CommentEntity();
        decision.setId(COMMENT_ID);
        decision.setStatus(status);
        return decision;
    }

    @Test
    void approvingPendingCommentTriggersUnifiedNotification() {
        CommentEntity stored = pending();
        when(commentService.getById(COMMENT_ID)).thenReturn(stored);

        assertEquals(ReturnCodeEnum.SUCCESS,
                examineService.examineComment(decision(TypeCode.NORMAL), request));

        assertEquals(TypeCode.NORMAL, stored.getStatus().intValue());
        verify(commentService).updateById(stored);
        // 关键：不再是只发回复通知，而是走统一入口（内部同时发回复 + @提及）
        verify(commentService).notifyWhenVisible(COMMENT_ID);
        verify(commentService, never()).send(any(), any(), any());
    }

    @Test
    void alreadyVisibleCommentDoesNotNotifyAgain() {
        CommentEntity stored = pending();
        stored.setStatus(TypeCode.NORMAL);
        when(commentService.getById(COMMENT_ID)).thenReturn(stored);

        examineService.examineComment(decision(TypeCode.NORMAL), request);

        verify(commentService, never()).notifyWhenVisible(anyLong());
    }

    @Test
    void rejectingCommentDoesNotNotify() {
        CommentEntity stored = pending();
        when(commentService.getById(COMMENT_ID)).thenReturn(stored);

        examineService.examineComment(decision(1), request);

        assertEquals(TypeCode.EXAM, stored.getStatus().intValue());
        verify(commentService, never()).notifyWhenVisible(anyLong());
    }
}
