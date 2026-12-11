package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.PollOptionEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 投票选项
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Mapper
public interface PollOptionDao extends BaseMapper<PollOptionEntity> {
}
