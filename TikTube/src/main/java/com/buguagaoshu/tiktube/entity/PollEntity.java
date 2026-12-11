package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 评论投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
@TableName("poll")
public class PollEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 发起投票的一级评论 ID（投票挂在评论上，随评论一起展示）
     */
    private Long commentId;

    private Long articleId;

    /**
     * 发起人 ID
     */
    private Long userId;

    /**
     * 投票问题
     */
    private String question;

    /**
     * 【0 进行中， 1 已结束】
     */
    private Integer status;

    /**
     * 结束时间（毫秒时间戳，null 表示不限）
     */
    private Long endTime;

    private Long createTime;
}
