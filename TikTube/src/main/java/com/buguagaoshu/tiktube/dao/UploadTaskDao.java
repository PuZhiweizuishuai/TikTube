package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.UploadTaskEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 分片上传会话
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Mapper
public interface UploadTaskDao extends BaseMapper<UploadTaskEntity> {

}
