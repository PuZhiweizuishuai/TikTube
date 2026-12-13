package com.buguagaoshu.tiktube.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 覆盖式设置用户角色
 */
@Data
public class UserRoleAssignDto {

    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @Valid
    private List<Binding> roles;

    @Data
    public static class Binding {

        @NotNull(message = "角色ID不能为空")
        private Long roleId;

        /**
         * 到期时间（毫秒时间戳），null 表示永久
         */
        private Long expireTime;
    }
}
