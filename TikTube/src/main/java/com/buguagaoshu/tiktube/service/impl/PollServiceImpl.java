package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import com.buguagaoshu.tiktube.entity.PollVoteEntity;
import com.buguagaoshu.tiktube.service.PollService;
import com.buguagaoshu.tiktube.vo.PollView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 投票实现（仅稿件级投票）。
 *
 * <p>三个容易踩坑、这里明确处理掉的点：
 * <ul>
 *     <li>「投票后可见结果」必须由服务端把票数清零，只在前端隐藏的话直接调接口就能读走结果；</li>
 *     <li>多选也要保证「一人一票」：先插 poll_ballot（(poll_id,user_id) 唯一），
 *         再插多条 poll_vote；并发下只有一个请求能拿到选票；</li>
 *     <li>百分比以参与人数为分母，单选合计 100%，多选可超过 100%（业内通行口径）。</li>
 * </ul>
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Slf4j
@Service
public class PollServiceImpl implements PollService {

    private static final int MIN_OPTIONS = 2;
    private static final int MAX_OPTIONS = 8;
    private static final int MAX_OPTION_LENGTH = 50;
    private static final int MAX_QUESTION_LENGTH = 100;

    /** comment_id = 0 表示投票挂在稿件本身（评论级投票已下线，保留该约定用于兼容历史数据） */
    private static final long ARTICLE_POLL_COMMENT_ID = 0L;

    private static final int SINGLE = 0;
    private static final int MULTIPLE = 1;
    private static final int RESULT_ALWAYS = 0;
    private static final int RESULT_AFTER_VOTE = 1;

    private final PollDao pollDao;
    private final PollOptionDao pollOptionDao;
    private final PollVoteDao pollVoteDao;
    private final PollBallotDao pollBallotDao;
    private final ArticleDao articleDao;

    public PollServiceImpl(PollDao pollDao,
                           PollOptionDao pollOptionDao,
                           PollVoteDao pollVoteDao,
                           PollBallotDao pollBallotDao,
                           ArticleDao articleDao) {
        this.pollDao = pollDao;
        this.pollOptionDao = pollOptionDao;
        this.pollVoteDao = pollVoteDao;
        this.pollBallotDao = pollBallotDao;
        this.articleDao = articleDao;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PollView createArticlePoll(Long articleId, PollSettingDto setting, long userId, boolean admin) {
        if (articleId == null || articleId <= 0) {
            return null;
        }
        ArticleEntity article = articleDao.selectById(articleId);
        if (article == null) {
            return null;
        }
        // 稿件作者或管理员可发起；其余用户（含普通登录用户）一律拒绝
        boolean owner = article.getUserId() != null && article.getUserId() == userId;
        if (!owner && !admin) {
            return null;
        }
        if (pollDao.selectCount(new QueryWrapper<PollEntity>()
                .eq("article_id", articleId).eq("comment_id", ARTICLE_POLL_COMMENT_ID)) > 0) {
            return null;
        }
        return insertPoll(ARTICLE_POLL_COMMENT_ID, articleId, setting, userId);
    }

    @Override
    public PollView getArticlePoll(Long articleId, Long userId) {
        if (articleId == null || articleId <= 0) {
            return null;
        }
        PollEntity poll = pollDao.selectOne(new QueryWrapper<PollEntity>()
                .eq("article_id", articleId)
                .eq("comment_id", ARTICLE_POLL_COMMENT_ID)
                .last("LIMIT 1"));
        if (poll == null) {
            return null;
        }
        return buildViews(List.of(poll), userId).get(poll.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PollView vote(Long pollId, List<Long> optionIds, long userId) {
        if (pollId == null || optionIds == null || optionIds.isEmpty()) {
            return null;
        }
        PollEntity poll = pollDao.selectById(pollId);
        if (poll == null || computeStatus(poll) != 0) {
            return null;
        }
        int mode = normalizeMode(poll);
        int maxChoices = mode == SINGLE ? 1 : normalizeMaxChoices(poll);
        Set<Long> selected = new LinkedHashSet<>();
        for (Long optionId : optionIds) {
            if (optionId == null || !selected.add(optionId)) {
                // 选项 ID 为空或重复选择同一选项
                return null;
            }
        }
        if (selected.isEmpty() || selected.size() > maxChoices) {
            return null;
        }
        Set<Long> validIds = pollOptionDao.selectList(
                        new QueryWrapper<PollOptionEntity>().eq("poll_id", pollId))
                .stream().map(PollOptionEntity::getId).collect(Collectors.toSet());
        if (!validIds.containsAll(selected)) {
            return null;
        }
        // 一人一票：先查一次给友好返回，选票表唯一键兜住并发
        Long exists = pollBallotDao.countByUser(pollId, userId);
        if (exists != null && exists > 0) {
            return null;
        }
        long now = System.currentTimeMillis();
        PollBallotEntity ballot = new PollBallotEntity();
        ballot.setPollId(pollId);
        ballot.setUserId(userId);
        ballot.setCreateTime(now);
        try {
            pollBallotDao.insert(ballot);
        } catch (Exception e) {
            log.warn("投票重复（并发唯一键冲突），pollId: {}, userId: {}", pollId, userId);
            return null;
        }
        for (Long optionId : selected) {
            PollVoteEntity vote = new PollVoteEntity();
            vote.setBallotId(ballot.getId());
            vote.setPollId(pollId);
            vote.setOptionId(optionId);
            vote.setUserId(userId);
            vote.setCreateTime(now);
            pollVoteDao.insert(vote);
        }
        return buildViews(List.of(poll), userId).get(pollId);
    }

    // -----------------------------------------------------------------------
    // 创建与校验
    // -----------------------------------------------------------------------

    private PollView insertPoll(long commentId, long articleId, PollSettingDto setting, long userId) {
        PollConfig config = normalizeSetting(setting);
        if (config == null) {
            return null;
        }
        PollEntity poll = new PollEntity();
        poll.setCommentId(commentId);
        poll.setArticleId(articleId);
        poll.setUserId(userId);
        poll.setQuestion(config.question());
        poll.setStatus(0);
        poll.setSelectionMode(config.selectionMode());
        poll.setMaxChoices(config.maxChoices());
        poll.setResultVisibility(config.resultVisibility());
        poll.setEndTime(config.endTime() > 0 ? config.endTime() : null);
        poll.setCreateTime(System.currentTimeMillis());
        if (pollDao.insert(poll) != 1) {
            return null;
        }
        int sort = 0;
        for (String content : config.options()) {
            PollOptionEntity option = new PollOptionEntity();
            option.setPollId(poll.getId());
            option.setContent(content);
            option.setSort(sort++);
            pollOptionDao.insert(option);
        }
        return buildViews(List.of(poll), userId).get(poll.getId());
    }

    /** 所有入口共用的参数校验与归一化，非法返回 null */
    private PollConfig normalizeSetting(PollSettingDto setting) {
        if (setting == null || setting.getQuestion() == null || setting.getOptions() == null) {
            return null;
        }
        String question = setting.getQuestion().trim();
        if (question.isEmpty() || question.length() > MAX_QUESTION_LENGTH) {
            return null;
        }
        List<String> cleaned = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (String raw : setting.getOptions()) {
            if (raw == null) {
                continue;
            }
            String text = raw.trim();
            if (text.isEmpty() || text.length() > MAX_OPTION_LENGTH || !unique.add(text)) {
                return null;
            }
            cleaned.add(text);
        }
        if (cleaned.size() < MIN_OPTIONS || cleaned.size() > MAX_OPTIONS) {
            return null;
        }
        int mode = setting.getSelectionMode() != null && setting.getSelectionMode() == MULTIPLE
                ? MULTIPLE : SINGLE;
        int maxChoices = 1;
        if (mode == MULTIPLE) {
            int requested = setting.getMaxChoices() == null ? 2 : setting.getMaxChoices();
            // 至少 1、至多不能超过选项总数；不合法输入收敛到合法区间
            maxChoices = Math.max(1, Math.min(requested, cleaned.size()));
        }
        long endTime = setting.getEndTime() == null ? 0L : setting.getEndTime();
        if (endTime < 0 || (endTime > 0 && endTime <= System.currentTimeMillis())) {
            // 截止时间必须晚于当前时间，否则等于发出一个已经结束的投票
            return null;
        }
        int visibility = setting.getResultVisibility() != null
                && setting.getResultVisibility() == RESULT_AFTER_VOTE
                ? RESULT_AFTER_VOTE : RESULT_ALWAYS;
        return new PollConfig(question, cleaned, mode, maxChoices, endTime, visibility);
    }

    private record PollConfig(String question, List<String> options, int selectionMode,
                              int maxChoices, long endTime, int resultVisibility) {
    }

    // -----------------------------------------------------------------------
    // 视图组装：批量与单个走同一段逻辑，保证规则不出现两套
    // -----------------------------------------------------------------------

    private Map<Long, PollView> buildViews(List<PollEntity> polls, Long viewerId) {
        if (polls == null || polls.isEmpty()) {
            return Map.of();
        }
        List<Long> pollIds = polls.stream().map(PollEntity::getId).collect(Collectors.toList());

        Map<Long, List<PollOptionEntity>> optionsMap = pollOptionDao.selectList(
                        new QueryWrapper<PollOptionEntity>()
                                .in("poll_id", pollIds)
                                .orderByAsc("sort"))
                .stream()
                .collect(Collectors.groupingBy(PollOptionEntity::getPollId,
                        LinkedHashMap::new, Collectors.toList()));

        Map<Long, Map<Long, Integer>> countMap = new HashMap<>();
        for (Map<String, Object> row : pollVoteDao.countByOptionBatch(pollIds)) {
            Long pollId = ((Number) row.get("pollId")).longValue();
            Long optionId = ((Number) row.get("optionId")).longValue();
            countMap.computeIfAbsent(pollId, k -> new HashMap<>())
                    .put(optionId, ((Number) row.get("cnt")).intValue());
        }

        Map<Long, Integer> voterMap = new HashMap<>();
        for (Map<String, Object> row : pollBallotDao.countVotersBatch(pollIds)) {
            voterMap.put(((Number) row.get("pollId")).longValue(),
                    ((Number) row.get("cnt")).intValue());
        }

        Map<Long, List<Long>> myVotes = new HashMap<>();
        if (viewerId != null && viewerId > 0) {
            List<PollVoteEntity> mine = pollVoteDao.selectUserVotes(pollIds, viewerId);
            if (mine != null) {
                for (PollVoteEntity vote : mine) {
                    myVotes.computeIfAbsent(vote.getPollId(), k -> new ArrayList<>())
                            .add(vote.getOptionId());
                }
            }
        }

        Map<Long, PollView> result = new HashMap<>();
        for (PollEntity poll : polls) {
            result.put(poll.getId(), buildView(poll,
                    optionsMap.get(poll.getId()),
                    countMap.getOrDefault(poll.getId(), Map.of()),
                    voterMap.getOrDefault(poll.getId(), 0),
                    myVotes.getOrDefault(poll.getId(), List.of()),
                    viewerId));
        }
        return result;
    }

    private PollView buildView(PollEntity poll, List<PollOptionEntity> options,
                               Map<Long, Integer> counts, int voterCount,
                               List<Long> myOptionIds, Long viewerId) {
        PollView view = new PollView();
        view.setId(poll.getId());
        view.setCommentId(poll.getCommentId());
        view.setArticleId(poll.getArticleId());
        view.setQuestion(poll.getQuestion());
        int mode = normalizeMode(poll);
        view.setSelectionMode(mode);
        view.setMaxChoices(mode == SINGLE ? 1 : normalizeMaxChoices(poll));
        view.setResultVisibility(poll.getResultVisibility() != null
                && poll.getResultVisibility() == RESULT_AFTER_VOTE
                ? RESULT_AFTER_VOTE : RESULT_ALWAYS);
        view.setEndTime(poll.getEndTime() == null ? 0L : poll.getEndTime());

        int status = computeStatus(poll);
        boolean voted = myOptionIds != null && !myOptionIds.isEmpty();
        boolean closed = status != 0;
        boolean showResults = view.getResultVisibility() == RESULT_ALWAYS || voted || closed;

        view.setStatus(status);
        view.setVoted(voted);
        view.setCanVote(viewerId != null && viewerId > 0 && !voted && !closed);
        view.setShowResults(showResults);
        view.setMyOptionIds(myOptionIds == null ? List.of() : myOptionIds);
        // 结果不可见时服务端就把票数清零，接口本身不会泄露结果
        view.setTotalVotes(showResults ? voterCount : 0);

        List<PollView.Option> optionViews = new ArrayList<>();
        if (options != null) {
            for (PollOptionEntity option : options) {
                PollView.Option ov = new PollView.Option();
                ov.setId(option.getId());
                ov.setContent(option.getContent());
                int cnt = showResults ? counts.getOrDefault(option.getId(), 0) : 0;
                ov.setCount(cnt);
                ov.setPercent(showResults && voterCount > 0
                        ? (int) Math.round(cnt * 100.0 / voterCount) : 0);
                optionViews.add(ov);
            }
        }
        view.setOptions(optionViews);
        return view;
    }

    private int normalizeMode(PollEntity poll) {
        return poll.getSelectionMode() != null && poll.getSelectionMode() == MULTIPLE
                ? MULTIPLE : SINGLE;
    }

    private int normalizeMaxChoices(PollEntity poll) {
        int value = poll.getMaxChoices() == null ? 1 : poll.getMaxChoices();
        return Math.max(1, value);
    }

    /** 手动结束、或已过截止时间都视为结束；0/NULL 表示不限时间 */
    private int computeStatus(PollEntity poll) {
        if (poll.getStatus() != null && poll.getStatus() != 0) {
            return poll.getStatus();
        }
        Long end = poll.getEndTime();
        if (end != null && end > 0 && System.currentTimeMillis() >= end) {
            return 1;
        }
        return 0;
    }
}
