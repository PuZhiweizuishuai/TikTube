package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.PollEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 评论投票
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Mapper
public interface PollDao extends BaseMapper<PollEntity> {
}
