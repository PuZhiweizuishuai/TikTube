package com.buguagaoshu.tiktube.service.impl;

import com.buguagaoshu.tiktube.cache.CountRecorder;
import com.buguagaoshu.tiktube.cache.WebConfigCache;
import com.buguagaoshu.tiktube.dto.ArtDanmakuDto;
import com.buguagaoshu.tiktube.entity.FileTableEntity;
import com.buguagaoshu.tiktube.enums.ArticleStatusEnum;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.TypeCode;
import com.buguagaoshu.tiktube.pipe.AiExaminePipe;
import com.buguagaoshu.tiktube.service.ArticleService;
import com.buguagaoshu.tiktube.service.FileTableService;
import com.buguagaoshu.tiktube.support.CurrentUser;
import com.buguagaoshu.tiktube.support.CurrentUserResolver;
import com.buguagaoshu.tiktube.utils.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;


import com.buguagaoshu.tiktube.dao.DanmakuDao;
import com.buguagaoshu.tiktube.entity.DanmakuEntity;
import com.buguagaoshu.tiktube.service.DanmakuService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Pu Zhiwei
 * */
@Service("danmakuService")
public class DanmakuServiceImpl extends ServiceImpl<DanmakuDao, DanmakuEntity> implements DanmakuService {

    private final ArticleService articleService;

    private final FileTableService fileTableService;

    private final CountRecorder countRecorder;

    private final WebConfigCache webConfigCache;

    private final IpUtil ipUtil;

    private final AiExaminePipe aiExaminePipe;

    private final CurrentUserResolver currentUserResolver;

    @Autowired
    public DanmakuServiceImpl(ArticleService articleService,
                              FileTableService fileTableService,
                              CountRecorder countRecorder,
                              WebConfigCache webConfigCache,
                              IpUtil ipUtil, AiExaminePipe aiExaminePipe,
                              CurrentUserResolver currentUserResolver) {
        this.articleService = articleService;
        this.fileTableService = fileTableService;
        this.countRecorder = countRecorder;
        this.webConfigCache = webConfigCache;
        this.ipUtil = ipUtil;
        this.aiExaminePipe = aiExaminePipe;
        this.currentUserResolver = currentUserResolver;
    }

    @Override
    public PageUtils queryPage(Map<String, Object> params) {
        IPage<DanmakuEntity> page = this.page(
                new Query<DanmakuEntity>().getPage(params),
                new QueryWrapper<DanmakuEntity>()
        );

        return new PageUtils(page);
    }

    /**
     * {
     *     text: '', // 弹幕文本
     *     time: 10, // 弹幕时间, 默认为当前播放器时间
     *     mode: 0, // 弹幕模式: 0: 滚动(默认)，1: 顶部，2: 底部
     *     color: '#FFFFFF', // 弹幕颜色，默认为白色
     *     border: false, // 弹幕是否有描边, 默认为 false
     *     style: {}, // 弹幕自定义样式, 默认为空对象
     * }
     * 区别在于 dplayer 的 mode 为 type
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnCodeEnum saveArtDanmaku(ArtDanmakuDto danmakuDto, HttpServletRequest request) {
        // 未登录返回 NO_LOGIN（未登录用户 ID 为 -1）
        long userId = currentUserResolver.currentUserIdOrAnonymous(request);
        if (userId == CurrentUser.ANONYMOUS_ID) {
            return ReturnCodeEnum.NO_LOGIN;
        }

        // ArticleEntity video = articleService.getById(danmakuDto.getId());
        FileTableEntity fileTableEntity = fileTableService.getById(danmakuDto.getId());
        if (fileTableEntity == null) {
            return ReturnCodeEnum.NOO_FOUND;
        }
        if (fileTableEntity.getArticleId() == null) {
            return ReturnCodeEnum.NOO_FOUND;
        }

        DanmakuEntity danmakuEntity = new DanmakuEntity();
        danmakuEntity.setAuthor(userId);
        danmakuEntity.setCreateTime(System.currentTimeMillis());
        danmakuEntity.setVideoId(danmakuDto.getId());
        danmakuEntity.setText(danmakuDto.getText());
        danmakuEntity.setColor(danmakuDto.getColor());
        danmakuEntity.setTime(danmakuDto.getTime());
        danmakuEntity.setType(danmakuDto.getType());
        String ip = ipUtil.getIpAddr(request);
        danmakuEntity.setIp(ip);
        danmakuEntity.setUa(ipUtil.getUa(request));
        danmakuEntity.setCity(ipUtil.getCity(ip));
        // TODO 升级完成后这部分可以删除
        // 去掉开头的 # 符号
        String cleanHex = danmakuDto.getColor().replace("#", "");
        // 将十六进制字符串转换为十进制整数
        danmakuEntity.setColorDec(Long.parseLong(cleanHex, 16));
        // 如果开启弹幕审核
        if (webConfigCache.getWebConfigData().getOpenDanmakuExam()) {
            danmakuEntity.setStatus(TypeCode.EXAM);
            this.save(danmakuEntity);
            if (webConfigCache.getWebConfigData().getOpenAIConfig()) {
                aiExaminePipe.submitDanmaku(danmakuEntity);
            }
            countRecorder.recordDanmaku(fileTableEntity.getArticleId(), 1L);
            return ReturnCodeEnum.NEED_EXAM;
        } else {
            danmakuEntity.setStatus(TypeCode.NORMAL);
            this.save(danmakuEntity);
            countRecorder.recordDanmaku(fileTableEntity.getArticleId(), 1L);
            return ReturnCodeEnum.SUCCESS;
        }
    }

    @Override
    public PageUtils getAllDanmaku(Map<String, Object> params) {
        QueryWrapper<DanmakuEntity> wrapper = new QueryWrapper<>();
        String userId = (String) params.get("userId");
        String videoId = (String) params.get("videoId");
        String status = (String) params.get("status");

        if (userId != null) {
            wrapper.eq("author", userId);
        }
        if (videoId != null) {
            wrapper.eq("video_id", videoId);
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("create_time");

        IPage<DanmakuEntity> page = this.page(
                new Query<DanmakuEntity>().getPage(params),
                wrapper
        );

        return new PageUtils(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleDanmakuStatus(long id) {
        DanmakuEntity danmaku = this.getById(id);
        if (danmaku == null) {
            return false;
        }
        FileTableEntity fileTableEntity = fileTableService.getById(danmaku.getVideoId());
        // 切换状态：正常 <-> 删除
        if (danmaku.getStatus().equals(ArticleStatusEnum.DELETE.getCode())) {
            danmaku.setStatus(ArticleStatusEnum.NORMAL.getCode());
            articleService.addDanmakuCount(fileTableEntity.getArticleId(), 1L);
        } else {
            danmaku.setStatus(ArticleStatusEnum.DELETE.getCode());
            articleService.addDanmakuCount(fileTableEntity.getArticleId(), -1L);
        }

        this.updateById(danmaku);
        return true;
    }

    @Override
    public List<DanmakuEntity> artDanmakuList(Long id, Integer max) {
        // 不走 Query.getPage：那是给用户分页参数用的（会被 WebConfigCache.listMaxCount 钳到 50），
        // 弹幕列表是播放器一次拉全量的内部接口，直接按上限取（1000，与 DanmakuController 一致）
        long limit = (max == null || max <= 0) ? 1000L : Math.min(max, 1000L);
        QueryWrapper<DanmakuEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("video_id", id);
        wrapper.eq("status", TypeCode.NORMAL);
        wrapper.orderByDesc("create_time");
        IPage<DanmakuEntity> page = this.page(
                new Page<>(1, limit),
                wrapper
        );
        // 脱敏：IP/UA/城市不下发到前端。就几百条的纯字段置空，
        // parallelStream 的线程切换开销比顺序遍历还大
        page.getRecords().forEach(d -> {
            d.setCity(null);
            d.setIp(null);
            d.setUa(null);
        });
        return page.getRecords();
    }

}