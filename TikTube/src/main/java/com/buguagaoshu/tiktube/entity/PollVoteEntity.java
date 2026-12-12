package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 选项票：一张选票（poll_ballot）下可以有多个选项（多选）。
 * (ballot_id, option_id) 唯一，防止同一次投票重复选同一个选项。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
@TableName("poll_vote")
public class PollVoteEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属选票 ID */
    private Long ballotId;

    private Long pollId;

    private Long optionId;

    private Long userId;

    private Long createTime;
}
