package com.buguagaoshu.tiktube.service.impl;

import com.buguagaoshu.tiktube.cache.CountRecorder;
import com.buguagaoshu.tiktube.cache.WebConfigCache;
import com.buguagaoshu.tiktube.config.WebConstant;
import com.buguagaoshu.tiktube.entity.ArticleEntity;
import io.jsonwebtoken.Claims;
import com.buguagaoshu.tiktube.entity.UserEntity;
import com.buguagaoshu.tiktube.enums.*;
import com.buguagaoshu.tiktube.model.CustomPage;
import com.buguagaoshu.tiktube.pipe.AiExaminePipe;
import com.buguagaoshu.tiktube.service.ArticleService;
import com.buguagaoshu.tiktube.service.NotificationService;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.service.UserService;
import com.buguagaoshu.tiktube.utils.*;
import com.buguagaoshu.tiktube.vo.CommentVo;
import com.buguagaoshu.tiktube.vo.CommentWithUserVo;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;

import com.buguagaoshu.tiktube.dao.CommentDao;
import com.buguagaoshu.tiktube.dao.LikeTableDao;
import com.buguagaoshu.tiktube.entity.CommentEntity;
import com.buguagaoshu.tiktube.service.CommentService;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletRequest;


@Service("commentService")
public class CommentServiceImpl extends ServiceImpl<CommentDao, CommentEntity> implements CommentService {

    private final ArticleService articleService;

    private final UserService userService;

    private final NotificationService notificationService;

    private final WebConfigCache webConfigCache;

    private final CountRecorder countRecorder;

    private final IpUtil ipUtil;

    private final AiExaminePipe aiExaminePipe;

    /**
     * 只用于批量查点赞状态：注入 LikeTableDao 而不是 LikeTableService，
     * 后者依赖 CommentService，会构成构造器循环依赖
     */
    private final LikeTableDao likeTableDao;

    private final PermissionService permissionService;

    /** 单个稿件最多置顶的评论数（对齐 Community 的口径，避免整页都是置顶） */
    private static final int MAX_TOP_COMMENTS = 3;

    @Autowired
    public CommentServiceImpl(ArticleService articleService,
                              UserService userService,
                              NotificationService notificationService,
                              WebConfigCache webConfigCache,
                              CountRecorder countRecorder,
                              IpUtil ipUtil, AiExaminePipe aiExaminePipe,
                              LikeTableDao likeTableDao,
                              PermissionService permissionService) {
        this.articleService = articleService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.webConfigCache = webConfigCache;
        this.countRecorder = countRecorder;
        this.ipUtil = ipUtil;
        this.aiExaminePipe = aiExaminePipe;
        this.likeTableDao = likeTableDao;
        this.permissionService = permissionService;
    }


    @Override
    public PageUtils queryPage(Map<String, Object> params, HttpServletRequest request) {
        Long article = Long.parseLong((String) params.get("article"));
        Integer type = Integer.parseInt((String) params.get("type"));
        Integer sort = Integer.parseInt((String) params.get("sort"));
        // 列表接口对游客开放，未登录时只跳过点赞状态查询
        Long userId = JwtUtil.getUserIdOrNull(request);
        if (type == CommentType.SECOND_COMMENT) {
            Long fatherId = Long.parseLong((String) params.get("fatherId"));
            return commentList(params, article, fatherId, 2, sort, userId);
        } else {
            return commentList(params, article, 0, 1, sort, userId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentEntity saveComment(CommentVo commentVo, HttpServletRequest request) {
        long userId = JwtUtil.getUserId(request);
        ArticleEntity articleEntity = articleService.getById(commentVo.getArticleId());
        if (articleEntity == null) {
            return null;
        }
        CommentEntity fatherComment = null;
        // 判断是否有权评论
        if (articleEntity.getExamineStatus() == 0
                || articleEntity.getExamineStatus() == 2
                || articleEntity.getStatus() == 1) {
            return null;
        }
        CommentEntity commentEntity = new CommentEntity();
        commentEntity.initComment();
        // 设置评论类型及评论ID
        commentEntity.setUserId(userId);
        commentEntity.setArticleId(articleEntity.getId());
        // 一级评论处理
        if (commentVo.getType() == 1) {
            commentEntity.setParentCommentId(0L);
            commentEntity.setParentUserId(0L);
            commentEntity.setType(1);
        } else {
            // 二级评论处理
            if (commentVo.getParentCommentId() == null) {
                return null;
            }
            // 获取父评论信息
            fatherComment = this.getById(commentVo.getParentCommentId());
            if (fatherComment == null) {
                return null;
            }
            if (fatherComment.getStatus() == 1) {
                return null;
            }
            // 判断是否是同一ID下的评论
            if (!fatherComment.getArticleId().equals(articleEntity.getId())) {
                return null;
            }
            // 补全父评论信息
            if (fatherComment.getCommentId() == null) {
                commentEntity.setCommentId(fatherComment.getId());
            } else {
                // 二级评论下的评论
                commentEntity.setCommentId(fatherComment.getCommentId());
            }

            commentEntity.setParentCommentId(fatherComment.getId());
            commentEntity.setParentUserId(fatherComment.getUserId());
            commentEntity.setType(2);


            if (!commentEntity.getCommentId().equals(commentEntity.getParentCommentId())) {
                countRecorder.recordComment(commentEntity.getCommentId(), 1L);
                //this.addCount("comment_count", commentEntity.getCommentId(), 1L);
            }
            countRecorder.recordComment(fatherComment.getId(), 1L);
            // this.addCount("comment_count", fatherComment.getId(), 1L);
        }
        String ip = ipUtil.getIpAddr(request);
        commentEntity.setIp(ip);
        commentEntity.setUa(ipUtil.getUa(request));
        commentEntity.setCity(ipUtil.getCity(ip));
        commentEntity.setComment(commentVo.getComment());
        // 如果开启评论审核
        if (webConfigCache.getWebConfigData().getOpenCommentExam()) {
            commentEntity.setStatus(TypeCode.EXAM);
            // 审核通过后再展示
            this.save(commentEntity);
            // 是否开启AI审核
            if (webConfigCache.getWebConfigData().getOpenAIConfig()) {
                aiExaminePipe.submitComment(commentEntity);
            }
            countRecorder.recordArticleComment(articleEntity.getId(), 1L);
            return commentEntity;
        } else {
            commentEntity.setStatus(TypeCode.NORMAL);
            // TODO 保存地址信息，包括视频等
            // 保存评论
            this.save(commentEntity);
            countRecorder.recordArticleComment(articleEntity.getId(), 1L);
            // 免审核时评论此刻已可见，走统一入口发回复通知 + @提及通知
            notifyWhenVisible(commentEntity.getId());
            return commentEntity;
        }
    }

    @Override
    public void send(CommentEntity commentEntity,
                     CommentEntity fatherComment,
                     ArticleEntity articleEntity) {
        // 一级评论只通知稿件作者，二级评论只通知评论作者
        if (commentEntity.getType() == 1) {
            notificationService.sendNotification(
                    commentEntity.getUserId(),
                    articleEntity.getUserId(),
                    articleEntity.getId(),
                    articleEntity.getId(),
                    commentEntity.getId(),
                    "稿件《" + articleEntity.getTitle() + "》收到新评论",
                    "",
                    commentEntity.getComment(),
                    NotificationType.REPLY_POST
            );
        } else {
            notificationService.sendNotification(
                    commentEntity.getUserId(),
                    commentEntity.getParentUserId(),
                    // 二级评论中回复的评论ID
                    commentEntity.getParentCommentId(),
                    articleEntity.getId(),
                    // 发送出的评论ID
                    commentEntity.getId(),
                    "你在稿件《" + articleEntity.getTitle() + "》下的评论：" +
                            (fatherComment == null ? "" : MyStringUtils.extractString(fatherComment.getComment(), 50)) + "收到新回复了",
                    "",
                    commentEntity.getComment(),
                    NotificationType.REPLY_COMMENT
            );
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer toggleCommentTop(long id, HttpServletRequest request) {
        // /api/comment/** 对游客放行，这里必须用 null 安全版本（getUserId 对游客会抛异常）
        Long userId = JwtUtil.getUserIdOrNull(request);
        if (userId == null) {
            return null;
        }
        CommentEntity comment = this.getById(id);
        if (comment == null || comment.getType() == null || comment.getType() != CommentType.FIRST_COMMENT) {
            // 只有一级评论可以置顶
            return null;
        }
        ArticleEntity article = articleService.getById(comment.getArticleId());
        if (article == null) {
            return null;
        }
        // /api/comment/** 对游客放行，LoginInterceptor 不会把角色写进 session，
        // 所以两条路都要看：session（已登录且经过拦截器）与 token 本身
        boolean admin = isAdmin(request);
        // 只有稿件作者或管理员可以置顶
        if (!admin && (article.getUserId() == null || !article.getUserId().equals(userId))) {
            return null;
        }
        int next = comment.getIsTop() != null && comment.getIsTop() == 1 ? 0 : 1;
        if (next == 1) {
            Long topped = this.count(new QueryWrapper<CommentEntity>()
                    .eq("article_id", comment.getArticleId())
                    .eq("type", CommentType.FIRST_COMMENT)
                    .eq("is_top", 1)
                    .eq("status", ArticleStatusEnum.NORMAL.getCode()));
            if (topped != null && topped >= MAX_TOP_COMMENTS) {
                return null;
            }
        }
        CommentEntity update = new CommentEntity();
        update.setId(id);
        update.setIsTop(next);
        update.setUpdateTime(System.currentTimeMillis());
        this.updateById(update);
        return next;
    }

    @Override
    public void notifyWhenVisible(long commentId) {
        CommentEntity comment = this.getById(commentId);
        if (comment == null || comment.getStatus() == null || comment.getStatus() != TypeCode.NORMAL) {
            // 还在审核 / 已删除：此时发通知会提前剧透，等审核通过再走这里
            return;
        }
        ArticleEntity article = articleService.getById(comment.getArticleId());
        if (article == null) {
            return;
        }
        CommentEntity fatherComment = null;
        if (comment.getType() != null && comment.getType() == CommentType.SECOND_COMMENT) {
            fatherComment = this.getById(comment.getParentCommentId());
        }
        send(comment, fatherComment, article);
        notifyMentions(comment, article);
    }

    @Override
    public void notifyMentions(CommentEntity commentEntity, ArticleEntity articleEntity) {
        // 用统一规则解析（排除邮箱片段、去重、扫描有上限），前后端与联想接口共用同一套口径
        Set<String> names = MentionUtil.extractNames(commentEntity.getComment());
        int sent = 0;
        for (String name : names) {
            if (sent >= MentionUtil.MAX_NOTIFY) {
                break;
            }
            UserEntity mentioned = userService.getOne(
                    new QueryWrapper<UserEntity>().eq("username", name).last("LIMIT 1"));
            if (mentioned == null || mentioned.getId() == null) {
                continue;
            }
            // 自己 @ 自己不用通知
            if (commentEntity.getUserId() != null && mentioned.getId().equals(commentEntity.getUserId())) {
                continue;
            }
            notificationService.sendNotification(
                    commentEntity.getUserId(),
                    mentioned.getId(),
                    articleEntity.getId(),
                    articleEntity.getId(),
                    commentEntity.getId(),
                    "有人在评论中提到了你",
                    "",
                    "《" + articleEntity.getTitle() + "》的评论：" +
                            MyStringUtils.extractString(commentEntity.getComment(), 100),
                    NotificationType.MENTION
            );
            sent++;
        }
    }

    @Override
    public PageUtils commentList(Map<String, Object> params, long articleId, long fatherId, int type, Integer sort, Long userId) {
        QueryWrapper<CommentEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("article_id", articleId);
        wrapper.eq("type", type);
        // 正常评论所有人可见；开启评论审核时，作者本人还要能看到自己「审核中」的评论，
        // 否则刚发完评论一刷新就消失，也就没法在这条一级评论上发起投票或置顶
        if (userId != null && userId > 0) {
            // 嵌套条件必须用 or(Consumer)：写成 .or().and(Consumer) 时 or() 会被紧随的
            // and(Consumer) 覆盖，最终拼出 (status = 0 AND (status = -1 AND user_id = ?))，
            // 两个状态互斥 → 登录用户永远查不到任何评论（游客走 else 分支所以正常）
            wrapper.and(w -> w.eq("status", ArticleStatusEnum.NORMAL.getCode())
                    .or(pending -> pending.eq("status", TypeCode.EXAM).eq("user_id", userId)));
        } else {
            wrapper.eq("status", ArticleStatusEnum.NORMAL.getCode());
        }
        if (type == CommentType.SECOND_COMMENT) {
            wrapper.eq("comment_id", fatherId);
        }
        // 置顶评论永远排最前：必须放在其它排序条件「之前」——MyBatis-Plus 的 orderBy 按调用顺序拼接，
        // 放后面会变成「先按时间/热度排，再按置顶排」，置顶就失效了
        wrapper.orderByDesc("is_top");
        if (sort != null) {
            if (sort == SortType.TIME_DESC) {
                wrapper.orderByDesc("create_time");
            } else if (sort == SortType.TOP_COMMENT) {
                wrapper.orderByDesc("comment_count");
            } else if (sort == SortType.TOP_START) {
                wrapper.orderByDesc("like_count");
            }
        }
        IPage<CommentEntity> page = this.page(
                new Query<CommentEntity>().getPage(params),
                wrapper
        );
        if (page.getRecords() == null || page.getRecords().isEmpty()) {
            return new PageUtils(page);
        }
        Set<Long> userSet = page.getRecords().stream().map(CommentEntity::getUserId).collect(Collectors.toSet());
        Set<Long> pUserSet = page.getRecords().stream().map(CommentEntity::getParentUserId).collect(Collectors.toSet());
        userSet.addAll(pUserSet);
        Map<Long, UserEntity> userMap = userService.listByIds(userSet).stream().collect(Collectors.toMap(UserEntity::getId, u -> u));

        // 一次批量查出本页评论的点赞状态，前端就不必为每条评论各发一次 /like/status
        Set<Long> likedIds = likedCommentIds(page.getRecords(), userId);

        List<CommentWithUserVo> commentWithUserVoList = new ArrayList<>();

        for (CommentEntity comment : page.getRecords()) {

            countRecorder.syncCommentCount(comment);

            CommentWithUserVo commentWithUserVo = new CommentWithUserVo();
            BeanUtils.copyProperties(comment, commentWithUserVo);
            BeanUtils.copyProperties(userMap.get(comment.getUserId()), commentWithUserVo);
            commentWithUserVo.setId(comment.getId());
            commentWithUserVo.setCreateTime(comment.getCreateTime());
            commentWithUserVo.setLiked(userId == null ? null : likedIds.contains(comment.getId()));
            UserEntity p = userMap.get(comment.getParentUserId());
            if (p != null) {
                commentWithUserVo.setParentUserName(p.getUsername());
            }
            commentWithUserVoList.add(commentWithUserVo);

        }

        return new PageUtils(commentWithUserVoList, page.getTotal(), page.getSize(), page.getCurrent());
    }

    @Override
    public PageUtils getAllComment(Map<String, Object> params) {
        QueryWrapper<CommentEntity> wrapper = new QueryWrapper<>();
        String userId = (String) params.get("userId");
        String articleId = (String) params.get("articleId");
        String status = (String) params.get("status");

        if (userId != null) {
            wrapper.eq("user_id", userId);
        }
        if (articleId != null) {
            wrapper.eq("article_id", articleId);
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("update_time");
        IPage<CommentEntity> page = this.page(
                new Query<CommentEntity>().getPage(params),
                wrapper
        );
        // 数据同步
        page.getRecords().forEach(countRecorder::syncCommentCount);

        return new PageUtils(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleCommentStatus(long id) {
        CommentEntity comment = this.getById(id);
        if (comment == null) {
            return false;
        }
        comment.setUpdateTime(System.currentTimeMillis());

        if (comment.getStatus().equals(ArticleStatusEnum.DELETE.getCode())) {
            // 恢复评论
            comment.setStatus(ArticleStatusEnum.NORMAL.getCode());
            articleService.addCount("comment_count", comment.getArticleId(), 1L);
            commentCountController(comment, 1L);
        } else {
            // 删除评论
            comment.setStatus(ArticleStatusEnum.DELETE.getCode());
            articleService.addCount("comment_count", comment.getArticleId(), -1L);
            commentCountController(comment, -1L);
        }
        this.updateById(comment);

        return true;
    }

    @Override
    public boolean hasUserCommentInArticle(long id, long userId) {
        QueryWrapper<CommentEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("article_id", id);
        wrapper.eq("user_id", userId);
        List<CommentEntity> list = this.list(wrapper);
        return list != null && !list.isEmpty();
    }

    public void commentCountController(CommentEntity comment, long count) {
        if (comment.getType().equals(CommentType.SECOND_COMMENT)) {
            // 更新父级评论数量与目标评论数量
            if (comment.getParentCommentId().equals(comment.getCommentId())) {
                addCount("comment_count", comment.getCommentId(), count);
            } else {
                addCount("comment_count", comment.getCommentId(), count);
                addCount("comment_count", comment.getParentCommentId(), count);
            }
        }
    }


    @Override
    public void addCount(String col, long commentId, long count) {
        // col 会被拼进 update 语句，只允许计数列白名单
        this.baseMapper.addCount(SQLFilter.checkedCountColumn(col), commentId, count);
    }

    /** 当前请求是否拥有「管理全部评论」的权限 */
    private boolean isAdmin(HttpServletRequest request) {
        Long userId = JwtUtil.getUserIdOrNull(request);
        return userId != null
                && permissionService.hasPermission(userId, PermissionEnum.COMMENT_MANAGE_ANY.getCode());
    }

    /**
     * 一次查出本页评论中当前用户已点赞的评论 ID；未登录返回空集，评论 VO 的 liked 保持 null
     */
    private Set<Long> likedCommentIds(List<CommentEntity> comments, Long userId) {
        if (userId == null || userId <= 0) {
            return Set.of();
        }
        Set<Long> commentIds = comments.stream().map(CommentEntity::getId).collect(Collectors.toSet());
        // type = 1 表示点赞对象是评论
        List<Long> likedIds = likeTableDao.selectLikedObjIds(commentIds, 1, userId);
        return likedIds == null ? Set.of() : new HashSet<>(likedIds);
    }

}