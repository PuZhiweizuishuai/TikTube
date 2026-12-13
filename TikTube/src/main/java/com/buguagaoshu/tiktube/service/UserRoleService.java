package com.buguagaoshu.tiktube.service;

import com.buguagaoshu.tiktube.dto.UserRoleAssignDto;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.vo.UserRoleView;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 用户角色绑定
 */
public interface UserRoleService {

    /**
     * 用户当前生效的角色
     */
    List<UserRoleView> listActiveViews(Long userId);

    /**
     * 批量查询多个用户当前生效的角色
     */
    Map<Long, List<UserRoleView>> mapActiveViews(Collection<Long> userIds);

    /**
     * 覆盖式设置用户角色。普通用户基础角色会自动保留，避免出现无角色用户
     */
    ReturnCodeEnum replaceUserRoles(UserRoleAssignDto dto, long operatorId);

    /**
     * 追加绑定单个角色，注册与后台新增用户时使用
     */
    void bindRole(Long userId, String roleCode, Long expireTime, long operatorId);

    /**
     * 用户是否拥有某个生效中的角色
     */
    boolean hasRole(Long userId, String roleCode);
}
