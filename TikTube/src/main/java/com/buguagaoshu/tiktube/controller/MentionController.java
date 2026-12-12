package com.buguagaoshu.tiktube.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.buguagaoshu.tiktube.entity.UserEntity;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.service.UserService;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.utils.MentionUtil;
import com.buguagaoshu.tiktube.vo.ResponseDetails;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @提及 的用户接口：输入框联想 + 正文渲染时的「用户名 → 用户」解析。
 *
 * <p>只返回 id / 用户名 / 头像 / 简介，不把 UserEntity 整个序列化出去（里面有密码、邮箱等字段）。
 * suggest 仅登录用户可用（防用户枚举滥用）；resolve 是正文渲染用的纯查询，对游客开放，
 * 且一次最多解析 20 个名字，避免被当作批量查询接口。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@RestController
public class MentionController {

    private static final String[] PUBLIC_COLUMNS = {
            "id", "username", "avatar_url", "introduction", "fans_count"
    };

    private final UserService userService;

    public MentionController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 输入 @ 后的候选用户。关键词为空时返回热门用户（按粉丝数），
     * 继续输入时按用户名前缀过滤；不符合 @ 规则的用户名一律不返回。
     *
     * <p>只对登录用户开放：这是唯一会按任意前缀扫用户表的接口，
     * 游客打开输入框时前端也不会发起请求，避免被当成用户枚举接口滥用。
     */
    @GetMapping("/api/mentions/suggest")
    public ResponseDetails suggest(@RequestParam(required = false, defaultValue = "") String keyword,
                                   HttpServletRequest request) {
        if (JwtUtil.getUserIdOrNull(request) == null) {
            return ResponseDetails.ok(ReturnCodeEnum.NO_LOGIN);
        }
        String key = sanitize(keyword);
        QueryWrapper<UserEntity> wrapper = new QueryWrapper<>();
        wrapper.select(PUBLIC_COLUMNS);
        if (!key.isEmpty()) {
            // likeRight 走预编译参数，key 里的 %/_ 已在 sanitize 里剔除
            wrapper.likeRight("username", key);
        }
        wrapper.orderByDesc("fans_count").orderByAsc("id");
        wrapper.last("LIMIT " + (MentionUtil.MAX_SUGGEST * 3L));

        List<Map<String, Object>> data = new ArrayList<>();
        for (UserEntity user : userService.list(wrapper)) {
            if (!MentionUtil.isMentionable(user.getUsername())) {
                continue;
            }
            data.add(toView(user));
            if (data.size() >= MentionUtil.MAX_SUGGEST) {
                break;
            }
        }
        return ResponseDetails.ok().put("data", data);
    }

    /**
     * 批量把正文里的用户名解析成用户，供前端把 {@code @用户名} 渲染成用户主页链接。
     * 解析不到的名字前端保持纯文本，不会误伤随手写的 @。
     */
    @GetMapping("/api/mentions/resolve")
    public ResponseDetails resolve(@RequestParam(required = false, defaultValue = "") String names) {
        Set<String> wanted = new LinkedHashSet<>();
        for (String part : names.split(",")) {
            String name = part.trim();
            if (MentionUtil.isMentionable(name)) {
                wanted.add(name);
            }
            if (wanted.size() >= 20) {
                break;
            }
        }
        if (wanted.isEmpty()) {
            return ResponseDetails.ok().put("data", List.of());
        }
        QueryWrapper<UserEntity> wrapper = new QueryWrapper<>();
        wrapper.select(PUBLIC_COLUMNS).in("username", wanted);
        List<Map<String, Object>> data = new ArrayList<>();
        for (UserEntity user : userService.list(wrapper)) {
            data.add(toView(user));
        }
        return ResponseDetails.ok().put("data", data);
    }

    /** 去掉 LIKE 通配符与危险空白，避免关键词里带 % 把全表扫出来 */
    private String sanitize(String keyword) {
        if (keyword == null) {
            return "";
        }
        String clean = keyword.trim().replaceAll("[%_\\\\\\s]", "");
        return clean.length() > 30 ? clean.substring(0, 30) : clean;
    }

    private Map<String, Object> toView(UserEntity user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", user.getId());
        view.put("username", user.getUsername());
        view.put("avatarUrl", user.getAvatarUrl());
        view.put("introduction", user.getIntroduction());
        return view;
    }
}
