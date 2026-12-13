package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 登录拦截器。
 *
 * <p>只负责「是否登录」以及把当前用户 ID 放进会话；
 * 角色与权限一律在 {@link PermissionInterceptor} 中按请求实时解析，
 * 不再把权限状态写进会话或依赖 JWT 里的角色声明做授权。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2020-09-01 17:20
 */
@Service
public class LoginInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Claims claims = JwtUtil.getUser(request);
        if (claims != null) {
            long userId = Long.parseLong(claims.getId());
            request.getSession().setAttribute(WebConstant.USER_ID, userId);
            return true;
        }
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED); // 401 状态码

        Map<String, Object> result = new HashMap<>();
        result.put("status", 0);
        result.put("message", "登录过期或未登录");
        result.put("timestamp", LocalDateTime.now().toString());

        PrintWriter writer = response.getWriter();
        writer.write(new ObjectMapper().writeValueAsString(result));
        writer.flush();
        writer.close();
        return false;
    }
}
