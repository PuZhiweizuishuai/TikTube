package com.buguagaoshu.tiktube.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增 / 修改角色
 */
@Data
public class RoleSaveDto {

    private Long id;

    /**
     * 角色标识，创建后不可修改。必须以 ROLE_ 开头，便于与权限码区分
     */
    @NotBlank(message = "角色标识不能为空")
    @Pattern(regexp = "^ROLE_[A-Z0-9_]{2,40}$", message = "角色标识必须以 ROLE_ 开头，只允许大写字母、数字和下划线")
    private String roleCode;

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 64, message = "角色名称不能超过 64 个字符")
    private String roleName;

    @Size(max = 255, message = "角色描述不能超过 255 个字符")
    private String description;

    private Integer sort;

    /**
     * 状态：0 启用，1 停用
     */
    private Integer status;
}
