package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 覆盖式设置角色权限
 */
@Data
public class RolePermissionUpdateDto {

    @NotNull(message = "角色ID不能为空")
    private Long roleId;

    /**
     * 该角色最终拥有的权限ID集合
     */
    private List<Long> permissionIds;
}
