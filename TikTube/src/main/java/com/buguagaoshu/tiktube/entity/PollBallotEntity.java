package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 选票：一个用户在一个投票里只有一张选票。
 *
 * <p>多选时一张选票对应多个选项（落在 poll_vote），但参与人数仍只算 1。
 * (poll_id, user_id) 唯一键是并发下「一人一票」的最终保证，
 * 先插选票再插选项票，两个并发请求只有一个能拿到选票。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@Data
@TableName("poll_ballot")
public class PollBallotEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pollId;

    private Long userId;

    private Long createTime;
}
