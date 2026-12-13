package com.buguagaoshu.tiktube.vo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @create 2025-04-18
 */
@Data
public class AdminAddUserData {
    @Email(message = "邮箱格式不正确")
    @NotBlank(message = "邮箱不能为空")
    String mail;

    @NotBlank(message = "用户名不能为空")
    String username;

    @NotBlank(message = "密码不能为空")
    String password;

    /**
     * 初始角色标识，为空时只绑定普通用户基础角色
     */
    String roleCode;

    String phone;

    /**
     * 角色到期时间（毫秒时间戳），为空表示永久
     */
    Long expireTime;
}
