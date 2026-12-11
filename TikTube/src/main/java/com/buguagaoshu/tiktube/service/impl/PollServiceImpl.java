package com.buguagaoshu.tiktube.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.buguagaoshu.tiktube.dao.CommentDao;
import com.buguagaoshu.tiktube.dao.PollDao;
import com.buguagaoshu.tiktube.dao.PollOptionDao;
import com.buguagaoshu.tiktube.dao.PollVoteDao;
import com.buguagaoshu.tiktube.entity.CommentEntity;
import com.buguagaoshu.tiktube.entity.PollEntity;
import com.buguagaoshu.tiktube.entity.PollOptionEntity;
import com.buguagaoshu.tiktube.entity.PollVoteEntity;
import com.buguagaoshu.tiktube.enums.CommentType;
import com.buguagaoshu.tiktube.service.PollService;
import com.buguagaoshu.tiktube.vo.CommentWithUserVo;
import com.buguagaoshu.tiktube.vo.PollView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 评论投票实现
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Slf4j
@Service
public class PollServiceImpl implements PollService {

    /** 选项数量上下限 */
    private static final int MIN_OPTIONS = 2;
    private static final int MAX_OPTIONS = 8;
    private static final int MAX_OPTION_LENGTH = 50;
    private static final int MAX_QUESTION_LENGTH = 100;

    private final PollDao pollDao;
    private final PollOptionDao pollOptionDao;
    private final PollVoteDao pollVoteDao;
    /** 用 Dao 而不是 CommentService：CommentServiceImpl 要调 PollService.fillPolls，
     *  反向再注入 CommentService 会构成构造器循环依赖 */
    private final CommentDao commentDao;

    public PollServiceImpl(PollDao pollDao,
                           PollOptionDao pollOptionDao,
                           PollVoteDao pollVoteDao,
                           CommentDao commentDao) {
        this.pollDao = pollDao;
        this.pollOptionDao = pollOptionDao;
        this.pollVoteDao = pollVoteDao;
        this.commentDao = commentDao;
    }

    @Override
    public void fillPolls(List<CommentWithUserVo> comments, Long userId) {
        if (comments == null || comments.isEmpty()) {
            return;
        }
        List<Long> commentIds = comments.stream()
                .filter(c -> c.getType() != null && c.getType() == CommentType.FIRST_COMMENT)
                .map(CommentWithUserVo::getId)
                .collect(Collectors.toList());
        if (commentIds.isEmpty()) {
            return;
        }
        List<PollEntity> polls = pollDao.selectList(
                new QueryWrapper<PollEntity>().in("comment_id", commentIds));
        if (polls.isEmpty()) {
            return;
        }
        List<Long> pollIds = polls.stream().map(PollEntity::getId).collect(Collectors.toList());
        Map<Long, List<PollOptionEntity>> optionsMap = pollOptionDao.selectList(
                        new QueryWrapper<PollOptionEntity>()
                                .in("poll_id", pollIds)
                                .orderByAsc("sort"))
                .stream()
                .collect(Collectors.groupingBy(PollOptionEntity::getPollId, LinkedHashMap::new, Collectors.toList()));
        // 票数：一次 group by 查出全部选项票数
        Map<Long, Map<Long, Integer>> countMap = new HashMap<>();
        for (Long pollId : pollIds) {
            Map<Long, Integer> m = new HashMap<>();
            for (Map<String, Object> row : pollVoteDao.countByOption(pollId)) {
                Long optionId = ((Number) row.get("optionId")).longValue();
                int cnt = ((Number) row.get("cnt")).intValue();
                m.put(optionId, cnt);
            }
            countMap.put(pollId, m);
        }
        // 当前用户在哪些投票里投了什么
        Map<Long, Long> myVotes = new HashMap<>();
        if (userId != null && userId > 0) {
            for (PollVoteEntity vote : pollVoteDao.selectUserVotes(pollIds, userId)) {
                myVotes.put(vote.getPollId(), vote.getOptionId());
            }
        }

        Map<Long, PollView> viewByComment = new HashMap<>();
        for (PollEntity poll : polls) {
            PollView view = buildView(poll, optionsMap.get(poll.getId()), countMap.get(poll.getId()),
                    myVotes.get(poll.getId()));
            viewByComment.put(poll.getCommentId(), view);
        }
        comments.forEach(c -> c.setPoll(viewByComment.get(c.getId())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PollView createPoll(Long commentId, String question, List<String> options, long userId) {
        if (commentId == null || question == null || options == null) {
            return null;
        }
        String q = question.trim();
        if (q.isEmpty() || q.length() > MAX_QUESTION_LENGTH) {
            return null;
        }
        List<String> cleaned = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (String opt : options) {
            if (opt == null) continue;
            String o = opt.trim();
            if (o.isEmpty() || o.length() > MAX_OPTION_LENGTH) {
                return null;
            }
            if (!unique.add(o)) {
                // 选项不能重复
                return null;
            }
            cleaned.add(o);
        }
        if (cleaned.size() < MIN_OPTIONS || cleaned.size() > MAX_OPTIONS) {
            return null;
        }

        CommentEntity comment = commentDao.selectById(commentId);
        if (comment == null
                || comment.getUserId() == null
                || comment.getUserId() != userId
                || comment.getType() == null
                || comment.getType() != CommentType.FIRST_COMMENT) {
            return null;
        }
        // 一条评论只能有一个投票
        if (pollDao.selectCount(new QueryWrapper<PollEntity>().eq("comment_id", commentId)) > 0) {
            return null;
        }

        long now = System.currentTimeMillis();
        PollEntity poll = new PollEntity();
        poll.setCommentId(commentId);
        poll.setArticleId(comment.getArticleId());
        poll.setUserId(userId);
        poll.setQuestion(q);
        poll.setStatus(0);
        poll.setCreateTime(now);
        if (pollDao.insert(poll) != 1) {
            return null;
        }
        int sort = 0;
        for (String content : cleaned) {
            PollOptionEntity option = new PollOptionEntity();
            option.setPollId(poll.getId());
            option.setContent(content);
            option.setSort(sort++);
            pollOptionDao.insert(option);
        }
        return buildView(poll,
                pollOptionDao.selectList(new QueryWrapper<PollOptionEntity>()
                        .eq("poll_id", poll.getId()).orderByAsc("sort")),
                new HashMap<>(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PollView vote(Long pollId, Long optionId, long userId) {
        if (pollId == null || optionId == null) {
            return null;
        }
        PollEntity poll = pollDao.selectById(pollId);
        if (poll == null || poll.getStatus() == null || poll.getStatus() != 0) {
            return null;
        }
        if (poll.getEndTime() != null && System.currentTimeMillis() > poll.getEndTime()) {
            return null;
        }
        PollOptionEntity option = pollOptionDao.selectById(optionId);
        if (option == null || !pollId.equals(option.getPollId())) {
            return null;
        }
        // 一人一票：唯一索引兜底，这里先查一次给友好返回
        Long exists = pollVoteDao.selectCount(new QueryWrapper<PollVoteEntity>()
                .eq("poll_id", pollId).eq("user_id", userId));
        if (exists != null && exists > 0) {
            return null;
        }
        PollVoteEntity vote = new PollVoteEntity();
        vote.setPollId(pollId);
        vote.setOptionId(optionId);
        vote.setUserId(userId);
        vote.setCreateTime(System.currentTimeMillis());
        try {
            pollVoteDao.insert(vote);
        } catch (Exception e) {
            // 并发下唯一索引冲突：视为已投过
            log.warn("投票重复，pollId: {}, userId: {}", pollId, userId);
            return null;
        }
        Map<Long, Integer> counts = new HashMap<>();
        for (Map<String, Object> row : pollVoteDao.countByOption(pollId)) {
            counts.put(((Number) row.get("optionId")).longValue(),
                    ((Number) row.get("cnt")).intValue());
        }
        return buildView(poll,
                pollOptionDao.selectList(new QueryWrapper<PollOptionEntity>()
                        .eq("poll_id", pollId).orderByAsc("sort")),
                counts, optionId);
    }

    /**
     * 组装投票视图：票数与占比一并算好，前端直接画
     */
    private PollView buildView(PollEntity poll, List<PollOptionEntity> options,
                               Map<Long, Integer> counts, Long myOptionId) {
        PollView view = new PollView();
        view.setId(poll.getId());
        view.setCommentId(poll.getCommentId());
        view.setQuestion(poll.getQuestion());
        view.setStatus(computeStatus(poll));
        view.setEndTime(poll.getEndTime());
        view.setVotedOptionId(myOptionId);
        List<PollView.Option> optionViews = new ArrayList<>();
        int total = 0;
        if (options != null) {
            for (PollOptionEntity option : options) {
                PollView.Option ov = new PollView.Option();
                ov.setId(option.getId());
                ov.setContent(option.getContent());
                int cnt = counts == null || counts.get(option.getId()) == null ? 0 : counts.get(option.getId());
                ov.setCount(cnt);
                total += cnt;
                optionViews.add(ov);
            }
        }
        for (PollView.Option ov : optionViews) {
            // 四舍五入到整数百分比，避免前端再算
            ov.setPercent(total == 0 ? 0 : (int) Math.round(ov.getCount() * 100.0 / total));
        }
        view.setTotalVotes(total);
        view.setOptions(optionViews);
        return view;
    }

    private Integer computeStatus(PollEntity poll) {
        if (poll.getStatus() != null && poll.getStatus() != 0) {
            return poll.getStatus();
        }
        if (poll.getEndTime() != null && System.currentTimeMillis() > poll.getEndTime()) {
            return 1;
        }
        return 0;
    }
}
