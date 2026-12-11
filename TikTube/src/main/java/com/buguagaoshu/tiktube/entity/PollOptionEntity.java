package com.buguagaoshu.tiktube.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 投票选项
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Data
@TableName("poll_option")
public class PollOptionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pollId;

    /**
     * 选项文本
     */
    private String content;

    /**
     * 选项顺序，越小越靠前
     */
    private Integer sort;
}
