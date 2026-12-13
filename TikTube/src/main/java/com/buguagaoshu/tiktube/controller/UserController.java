package com.buguagaoshu.tiktube.controller;

import com.buguagaoshu.tiktube.config.WebConstant;
import com.buguagaoshu.tiktube.dto.LoginDetails;
import com.buguagaoshu.tiktube.dto.PasswordDto;
import com.buguagaoshu.tiktube.dto.UserRoleAssignDto;
import com.buguagaoshu.tiktube.entity.UserEntity;
import com.buguagaoshu.tiktube.enums.NotificationType;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.enums.TypeCode;
import com.buguagaoshu.tiktube.service.NotificationService;
import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.service.UserRoleService;
import com.buguagaoshu.tiktube.service.UserService;
import com.buguagaoshu.tiktube.support.RequirePermission;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.utils.MyStringUtils;
import com.buguagaoshu.tiktube.utils.PageUtils;
import com.buguagaoshu.tiktube.vo.AdminAddUserData;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import com.buguagaoshu.tiktube.vo.TOTPLoginKey;
import com.buguagaoshu.tiktube.vo.User;
import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;
import com.buguagaoshu.tiktube.vo.UserRoleView;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2020-09-05 14:48
 */
@RestController
public class UserController {
    private final UserService userService;

    private final UserRoleService userRoleService;

    private final PermissionService permissionService;

    private final NotificationService notificationService;

    @Autowired
    public UserController(UserService userService,
                          UserRoleService userRoleService,
                          PermissionService permissionService,
                          NotificationService notificationService) {
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.permissionService = permissionService;
        this.notificationService = notificationService;
    }


    @PostMapping("/api/login")
    public ResponseDetails login(@Valid @RequestBody LoginDetails loginDetails,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        return ResponseDetails.ok().put("data", userService.login(loginDetails, request, response));
    }

    @PostMapping("/api/login/totp")
    public ResponseDetails loginTOTP(@RequestBody TOTPLoginKey totpLoginKey,
                                     HttpServletResponse response,
                                     HttpServletRequest request) {
        return ResponseDetails.ok().put("data", userService.loginTOTP(totpLoginKey, request, response));
    }


    @PostMapping("/api/register")
    public ResponseDetails register(@Valid @RequestBody UserEntity userEntity, HttpServletRequest request) {
        return ResponseDetails.ok(userService.register(userEntity, request));
    }

    @PostMapping("/api/logout")
    public ResponseDetails logout(HttpServletRequest request, HttpServletResponse response) {
        Cookie cookie = WebUtils.getCookie(request, WebConstant.COOKIE_TOKEN);
        if (cookie == null) {
            return ResponseDetails.ok(0, "没有登录");
        }
        cookie.setValue(null);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
        return ResponseDetails.ok(200, "退出成功！");
    }

    @GetMapping("/api/user/info/{id}")
    public ResponseDetails userInfo(@PathVariable("id") Long userId) {
        return ResponseDetails.ok().put("data", userService.userInfo(userId));
    }

    /**
     * 当前登录用户的角色与权限。
     * 前端刷新页面或管理员调整角色后，用它重新拉取，不需要强制用户重新登录。
     */
    @GetMapping("/api/user/permissions")
    public ResponseDetails myPermissions(HttpServletRequest request) {
        Long userId = JwtUtil.getUserIdOrNull(request);
        if (userId == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        UserPermissionSnapshot snapshot = permissionService.snapshotOf(userId);
        Map<String, Object> data = new HashMap<>();
        data.put("roles", snapshot.roles());
        data.put("permissions", snapshot.permissions());
        return ResponseDetails.ok().put("data", data);
    }

    @PostMapping("/api/user/forgot/password")
    public ResponseDetails forgotPassword(@RequestBody UserEntity user) {
        return ResponseDetails.ok(userService.forgotPassword(user));
    }

    @PostMapping("/api/user/update/avatar")
    public ResponseDetails updateUserAvatar(@Valid @RequestBody User user,
                                            HttpServletRequest request) {
        return ResponseDetails.ok(userService.updateAvatar(user, request));
    }

    @PostMapping("/api/user/update/top")
    public ResponseDetails updateTopImage(@Valid @RequestBody User user,
                                          HttpServletRequest request) {
        return ResponseDetails.ok(userService.updateTopImage(user, request));
    }

    @PostMapping("/api/user/update/password")
    public ResponseDetails updatePassword(@Valid @RequestBody PasswordDto passwordDto,
                                          HttpServletRequest request,
                                          HttpServletResponse response) {
        return ResponseDetails.ok(userService.updatePassword(passwordDto, request, response));
    }


    @PostMapping("/api/user/update/info")
    public ResponseDetails updateInfo(@Valid @RequestBody User user,
                                      HttpServletRequest request) {
        return ResponseDetails.ok(userService.updateInfo(user, request));
    }

    @GetMapping("/api/user/list/search")
    public ResponseDetails searchUser(@RequestParam Map<String, Object> params) {
        String search = (String) params.get("search");
        if (search != null && !search.isEmpty()) {
            PageUtils pageUtils = userService.userList(params);
            List<User> list = (List<User>) pageUtils.getList();
            list.forEach(u -> u.setMail(""));
            return ResponseDetails.ok().put("data", pageUtils);
        }
        return ResponseDetails.ok();
    }


    /**
     * 管理员读取用户列表
     */
    @GetMapping("/api/admin/user/list")
    @RequirePermission("admin:user:view")
    public ResponseDetails userList(@RequestParam Map<String, Object> params) {
        return ResponseDetails.ok().put("data", userService.userList(params));
    }

    /**
     * 读取某个用户当前生效的角色
     */
    @GetMapping("/api/admin/user/roles/{userId}")
    @RequirePermission("admin:user:role")
    public ResponseDetails userRoles(@PathVariable Long userId) {
        return ResponseDetails.ok().put("data", userRoleService.listActiveViews(userId));
    }

    /**
     * 覆盖式设置用户角色（多角色 + 每个角色独立的到期时间）
     */
    @PostMapping("/api/admin/user/roles")
    @RequirePermission("admin:user:role")
    public ResponseDetails assignUserRoles(@Valid @RequestBody UserRoleAssignDto dto,
                                           HttpServletRequest request) {
        if (userService.getById(dto.getUserId()) == null) {
            return ResponseDetails.ok(ReturnCodeEnum.USER_NOT_FIND);
        }
        long operatorId = JwtUtil.getUserId(request);
        ReturnCodeEnum result = userRoleService.replaceUserRoles(dto, operatorId);
        if (result == ReturnCodeEnum.SUCCESS) {
            notifyRoleChange(operatorId, dto.getUserId());
        }
        return ResponseDetails.ok(result);
    }

    /**
     * 角色调整后通知用户；保留原来 VIP 到期的提示文案
     */
    private void notifyRoleChange(long operatorId, Long userId) {
        List<UserRoleView> roles = userRoleService.listActiveViews(userId);
        Optional<UserRoleView> vip = roles.stream()
                .filter(role -> RoleTypeEnum.VIP.getRole().equals(role.getRoleCode()))
                .findFirst();
        if (vip.isEmpty()) {
            return;
        }
        UserRoleView role = vip.get();
        String expiry = role.getExpireTime() == null
                ? "永久有效" : "有效期至：" + MyStringUtils.formatTime(role.getExpireTime());
        notificationService.sendNotification(
                operatorId,
                userId,
                -1,
                -1,
                -1,
                "恭喜你，已经成为尊贵的 VIP 用户",
                "",
                "管理员已经将你设置为 VIP 用户，" + expiry,
                NotificationType.SYSTEM
        );
    }

    @PostMapping("/api/admin/user/update/pwd")
    @RequirePermission("admin:user:manage")
    public ResponseDetails resetPassword(@RequestBody UserEntity userEntity) {
        return ResponseDetails.ok().put("data", userService.resetPassword(userEntity));
    }

    @PostMapping("/api/admin/user/add")
    @RequirePermission("admin:user:manage")
    public ResponseDetails adminAddUser(@RequestBody AdminAddUserData adminAddUserData,
                                        HttpServletRequest request) {
        return ResponseDetails.ok(userService.addUser(adminAddUserData, request));
    }


    /**
     * 封禁用户
     * */
    @PostMapping("/api/admin/user/lock")
    @RequirePermission("admin:user:manage")
    public ResponseDetails lockUser(@RequestBody UserEntity userEntity, HttpServletRequest request) {
        long adminUserId = JwtUtil.getUserId(request);
        boolean b = userService.lockUser(userEntity, adminUserId);
        String title = "账号已被管理员解封！";
        String content = "由于您近期表现良好，管理员已提前解封您的账号！";
        if (userEntity.getStatus().equals(TypeCode.USER_LOCK)) {
            title = "账号被封禁！";
            if (userEntity.getBlockEndTime().equals(0L)) {
                content = "由于您近期多次违反社区规定，账号已被永久封禁！";
            } else {
                content = "由于您近期多次违反社区规定，账号已被封禁到：" + MyStringUtils.formatTime(userEntity.getBlockEndTime());
            }
        }
        if (b) {
            notificationService.sendNotification(
                    adminUserId,
                    userEntity.getId(),
                    -1,
                    -1,
                    -1,
                    title,
                    "",
                    content,
                    NotificationType.SYSTEM
            );
        }

        return ResponseDetails.ok().put("data", b);
    }
}
