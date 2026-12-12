package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.dao.ArticleDao;
import com.buguagaoshu.tiktube.dao.PollBallotDao;
import com.buguagaoshu.tiktube.dao.PollDao;
import com.buguagaoshu.tiktube.dao.PollOptionDao;
import com.buguagaoshu.tiktube.dao.PollVoteDao;
import com.buguagaoshu.tiktube.dto.PollSettingDto;
import com.buguagaoshu.tiktube.entity.ArticleEntity;
import com.buguagaoshu.tiktube.entity.PollBallotEntity;
import com.buguagaoshu.tiktube.entity.PollEntity;
import com.buguagaoshu.tiktube.entity.PollOptionEntity;
import com.buguagaoshu.tiktube.service.impl.PollServiceImpl;
import com.buguagaoshu.tiktube.vo.PollView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 投票规则的回归保护，重点覆盖业内最容易做错的两条：
 * 「投票后可见」必须在服务端清零票数，以及多选也要保证一人一票且不能超选。
 */
class PollServiceImplTest {

    private static final long POLL_ID = 9L;
    private static final long OPTION_A = 101L;
    private static final long OPTION_B = 102L;
    private static final long OPTION_C = 103L;
    private static final long USER_ID = 7L;

    private PollDao pollDao;
    private PollOptionDao pollOptionDao;
    private PollVoteDao pollVoteDao;
    private PollBallotDao pollBallotDao;
    private ArticleDao articleDao;
    private PollServiceImpl service;

    @BeforeEach
    void setUp() {
        pollDao = mock(PollDao.class);
        pollOptionDao = mock(PollOptionDao.class);
        pollVoteDao = mock(PollVoteDao.class);
        pollBallotDao = mock(PollBallotDao.class);
        articleDao = mock(ArticleDao.class);
        service = new PollServiceImpl(pollDao, pollOptionDao, pollVoteDao, pollBallotDao, articleDao);

        when(pollOptionDao.selectList(any())).thenReturn(options());
        // 模拟已有 10 人参与：A 7 票、B 3 票
        List<Map<String, Object>> counts = new ArrayList<>();
        counts.add(Map.of("pollId", POLL_ID, "optionId", OPTION_A, "cnt", 7L));
        counts.add(Map.of("pollId", POLL_ID, "optionId", OPTION_B, "cnt", 3L));
        when(pollVoteDao.countByOptionBatch(any())).thenReturn(counts);
        when(pollBallotDao.countVotersBatch(any()))
                .thenReturn(List.of(Map.of("pollId", POLL_ID, "cnt", 10L)));
    }

    private List<PollOptionEntity> options() {
        return List.of(option(OPTION_A, "A"), option(OPTION_B, "B"), option(OPTION_C, "C"));
    }

    private PollOptionEntity option(long id, String content) {
        PollOptionEntity entity = new PollOptionEntity();
        entity.setId(id);
        entity.setPollId(POLL_ID);
        entity.setContent(content);
        entity.setSort(0);
        return entity;
    }

    private PollEntity poll(int resultVisibility, int selectionMode, int maxChoices, Long endTime) {
        PollEntity poll = new PollEntity();
        poll.setId(POLL_ID);
        poll.setCommentId(0L);
        poll.setArticleId(3L);
        poll.setUserId(1L);
        poll.setQuestion("选哪个？");
        poll.setStatus(0);
        poll.setResultVisibility(resultVisibility);
        poll.setSelectionMode(selectionMode);
        poll.setMaxChoices(maxChoices);
        poll.setEndTime(endTime);
        return poll;
    }

    @Test
    void resultsHiddenUntilVotedAreZeroedOnServer() {
        when(pollDao.selectOne(any())).thenReturn(poll(1, 0, 1, null));

        // 游客（未登录、未投票）读接口，不能拿到任何票数信息
        PollView view = service.getArticlePoll(3L, null);

        assertNotNull(view);
        assertFalse(view.getShowResults());
        assertFalse(view.getCanVote());
        assertEquals(0, view.getTotalVotes());
        assertTrue(view.getOptions().stream().allMatch(o -> o.getCount() == 0 && o.getPercent() == 0));
        // 选项本身仍要返回，否则前端无法渲染可点击的选项
        assertEquals(3, view.getOptions().size());
    }

    @Test
    void alwaysVisibleResultsUseVoterCountAsDenominator() {
        when(pollDao.selectOne(any())).thenReturn(poll(0, 0, 1, null));

        PollView view = service.getArticlePoll(3L, null);

        assertTrue(view.getShowResults());
        assertEquals(10, view.getTotalVotes());
        assertEquals(7, view.getOptions().get(0).getCount());
        assertEquals(70, view.getOptions().get(0).getPercent());
        assertEquals(3, view.getOptions().get(1).getCount());
        assertEquals(30, view.getOptions().get(1).getPercent());
        // 游客不能投票，但可以直接看结果
        assertFalse(view.getCanVote());
    }

    @Test
    void expiredPollCannotBeVoted() {
        when(pollDao.selectById(POLL_ID))
                .thenReturn(poll(0, 0, 1, System.currentTimeMillis() - 10_000L));

        assertNull(service.vote(POLL_ID, List.of(OPTION_A), USER_ID));
        verify(pollBallotDao, never()).insert(any(PollBallotEntity.class));
    }

    @Test
    void singleChoiceRejectsMultipleOptions() {
        when(pollDao.selectById(POLL_ID)).thenReturn(poll(0, 0, 1, null));

        assertNull(service.vote(POLL_ID, List.of(OPTION_A, OPTION_B), USER_ID));
        verify(pollBallotDao, never()).insert(any(PollBallotEntity.class));
    }

    @Test
    void multipleChoiceRejectsMoreThanMaxChoices() {
        when(pollDao.selectById(POLL_ID)).thenReturn(poll(0, 1, 2, null));

        assertNull(service.vote(POLL_ID, List.of(OPTION_A, OPTION_B, OPTION_C), USER_ID));
        verify(pollBallotDao, never()).insert(any(PollBallotEntity.class));
    }

    @Test
    void alreadyVotedUserCannotVoteAgain() {
        when(pollDao.selectById(POLL_ID)).thenReturn(poll(0, 1, 2, null));
        when(pollBallotDao.countByUser(POLL_ID, USER_ID)).thenReturn(1L);

        assertNull(service.vote(POLL_ID, List.of(OPTION_A, OPTION_B), USER_ID));
        verify(pollBallotDao, never()).insert(any(PollBallotEntity.class));
    }

    // -----------------------------------------------------------------------
    // 发起权限：只有稿件作者或管理员
    // -----------------------------------------------------------------------

    private ArticleEntity articleOwnedBy(long ownerId) {
        ArticleEntity article = new ArticleEntity();
        article.setId(3L);
        article.setUserId(ownerId);
        return article;
    }

    private PollSettingDto setting() {
        PollSettingDto dto = new PollSettingDto();
        dto.setQuestion("选哪个？");
        dto.setOptions(List.of("A", "B", "C"));
        return dto;
    }

    private void stubCreateSuccess() {
        when(pollDao.selectCount(any())).thenReturn(0L);
        when(pollDao.insert(any(PollEntity.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, PollEntity.class).setId(POLL_ID);
            return 1;
        });
        when(pollOptionDao.insert(any(PollOptionEntity.class))).thenReturn(1);
    }

    @Test
    void articleAuthorCanCreatePoll() {
        when(articleDao.selectById(3L)).thenReturn(articleOwnedBy(USER_ID));
        stubCreateSuccess();

        assertNotNull(service.createArticlePoll(3L, setting(), USER_ID, false));
    }

    @Test
    void adminCanCreatePollOnOthersArticle() {
        // 稿件属于别人，但请求者是管理员 → 允许
        when(articleDao.selectById(3L)).thenReturn(articleOwnedBy(99L));
        stubCreateSuccess();

        assertNotNull(service.createArticlePoll(3L, setting(), USER_ID, true));
    }

    @Test
    void normalUserCannotCreatePollOnOthersArticle() {
        when(articleDao.selectById(3L)).thenReturn(articleOwnedBy(99L));

        assertNull(service.createArticlePoll(3L, setting(), USER_ID, false));
        verify(pollDao, never()).insert(any(PollEntity.class));
    }
}
