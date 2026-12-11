package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 投票记录（一人一票，poll_id + user_id 唯一）
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
@TableName("poll_vote")
public class PollVoteEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pollId;

    private Long optionId;

    private Long userId;

    private Long createTime;
}
