package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.SysRolePermissionEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色权限关联
 */
@Mapper
public interface SysRolePermissionDao extends BaseMapper<SysRolePermissionEntity> {
}
