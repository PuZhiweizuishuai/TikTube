package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.cache.WebConfigCache;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.utils.IpUtil;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 投稿权限拦截器
 * <p>
 * 是否放行普通用户投稿由「系统设置 - 投稿权限设置」决定（{@link WebConfigData}），
 * 不再需要通过注释/取消注释 {@link WebConfig} 里的拦截配置来切换演示环境与生产环境。
 * VIP 与管理员始终放行。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @create 2025-04-20
 */
@Service
@Slf4j
public class VipInterceptor implements HandlerInterceptor {

    /**
     * 受投稿权限设置控制的接口
     */
    private enum PostApi {
        /**
         * 发布视频、上传视频文件、上传视频封面
         *
         * <p>{@code /api/upload/video/*} 是分片上传的五个接口。拦截器用
         * {@code postApi.match(servletPath)} 做<b>精确</b>匹配，漏登记的路径
         * {@code postApi == null} 会直接放行 —— 后台「关闭普通用户投稿视频」
         * 的开关就会对分片接口完全失效。新增上传通道时必须同步登记。
         */
        VIDEO("当前系统设置未开放普通用户投稿视频！",
                List.of("/api/article/video", "/api/upload/video", "/api/upload/photo",
                        "/api/upload/video/init", "/api/upload/video/status",
                        "/api/upload/video/chunk", "/api/upload/video/complete",
                        "/api/upload/video/abort")),
        /**
         * 发布文章、上传文章正文素材与文章封面
         */
        ARTICLE("当前系统设置未开放普通用户投稿文章！",
                List.of("/api/article/text", "/api/upload/article", "/api/upload/article/cover")),
        /**
         * 修改、删除已投稿的内容（视频与文章共用这些接口），只跟随总开关
         */
        MANAGE("当前系统设置未开放普通用户修改和删除投稿内容！",
                List.of("/api/article/video/update", "/api/article/text/update", "/api/studio/article/delete"));

        private final String message;
        private final List<String> paths;

        PostApi(String message, List<String> paths) {
            this.message = message;
            this.paths = paths;
        }

        /**
         * 该接口是否对普通用户开放
         */
        boolean openTo(WebConfigData webConfigData) {
            if (!Boolean.TRUE.equals(webConfigData.getOpenNormalUserPost())) {
                return false;
            }
            return switch (this) {
                case VIDEO -> Boolean.TRUE.equals(webConfigData.getOpenNormalUserPostVideo());
                case ARTICLE -> Boolean.TRUE.equals(webConfigData.getOpenNormalUserPostArticle());
                // 总开关打开即允许管理自己已发布的内容，不受分类开关限制
                case MANAGE -> true;
            };
        }
    }

    /**
     * 带路径变量、必须额外注册 {@code path + "/**"} 才能命中拦截器的投稿接口
     *
     * <p><b>不要给所有路径都加通配。</b>{@code /api/article/video/{id}}（GET 视频详情）、
     * {@code /api/article/text/{id}}（GET 文章详情）、{@code /api/article/text/password}
     * （POST 密码阅读）都是公开接口，登录拦截器已把 {@code /api/article/**} 排除在外，
     * 投稿拦截器再补一层 {@code /**} 就会连游客浏览一起挡掉。
     * 只有确实带路径变量的投稿接口才需要登记到这里。
     */
    private static final List<String> PREFIX_PATHS = List.of("/api/upload/video/status");

    /**
     * 拦截器需要注册的全部接口
     *
     * <p>精确路径之外，只给 {@link #PREFIX_PATHS} 补 {@code path + "/**"}：
     * {@code match} 允许前缀兜底，而 Spring 的 {@code addPathPatterns} 不做前缀匹配，
     * {@code /api/upload/video/status/{uploadId}} 这类带路径变量的接口必须靠 {@code /**} 才能命中拦截器。
     */
    public static String[] postApiPaths() {
        List<String> patterns = new ArrayList<>();
        for (PostApi postApi : PostApi.values()) {
            patterns.addAll(postApi.paths);
        }
        for (String path : PREFIX_PATHS) {
            patterns.add(path + "/**");
        }
        return patterns.toArray(new String[0]);
    }

    /**
     * 接口归属哪个投稿开关，不属于任何投稿接口时返回 {@code null}
     *
     * <p>先按精确路径查一遍，全部落空才做前缀兜底。
     * 顺序不能反过来：{@code /api/article/video/update}（MANAGE）是
     * {@code /api/article/video}（VIDEO）的子路径，先做前缀会把它误判成 VIDEO，
     * 导致「改稿」跟着「发视频」的开关走。
     * 前缀兜底同样只对 {@link #PREFIX_PATHS} 生效，避免公开读接口被误判成投稿接口。
     */
    private static PostApi match(String servletPath) {
        for (PostApi postApi : PostApi.values()) {
            if (postApi.paths.contains(servletPath)) {
                return postApi;
            }
        }
        for (String path : PREFIX_PATHS) {
            if (servletPath.startsWith(path + "/")) {
                for (PostApi postApi : PostApi.values()) {
                    if (postApi.paths.contains(path)) {
                        return postApi;
                    }
                }
            }
        }
        return null;
    }

    private final IpUtil ipUtil;

    private final WebConfigCache webConfigCache;

    @Autowired
    public VipInterceptor(IpUtil ipUtil, WebConfigCache webConfigCache) {
        this.ipUtil = ipUtil;
        this.webConfigCache = webConfigCache;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String servletPath = request.getServletPath();
        // 先判断是不是投稿接口：非投稿接口的登录要求由 LoginInterceptor 负责，
        // 本拦截器只管「投稿开关」，不能越权把 /api/article/** 下允许匿名浏览的接口挡掉
        PostApi postApi = match(servletPath);
        if (postApi == null) {
            return true;
        }
        Claims claims = JwtUtil.getUser(request);
        if (claims == null) {
            log.warn("访问 ip 为 {} 未登录访问 {} 接口被拦截", ipUtil.getIpAddr(request), servletPath);
            unauthorized(response);
            return false;
        }
        String role = (String) claims.get(WebConstant.ROLE_KEY);
        if (RoleTypeEnum.VIP.getRole().equals(role) || RoleTypeEnum.ADMIN.getRole().equals(role)) {
            return true;
        }
        WebConfigData webConfigData = webConfigCache.getWebConfigData();
        // 配置尚未加载时不误伤已登录用户，保持原来的放行口径
        if (webConfigData == null || postApi.openTo(webConfigData)) {
            return true;
        }
        log.warn("用户id为 {} 的用户访问 {} 接口被拦截，访问 ip 为 {}", claims.getId(), servletPath, ipUtil.getIpAddr(request));
        reject(response, postApi.message);
        return false;
    }

    /**
     * 以业务状态码返回，前端各投稿表单已有的 json.status / json.message 处理逻辑能直接展示提示
     */
    private void reject(HttpServletResponse response, String message) throws Exception {
        write(response, HttpServletResponse.SC_OK, ReturnCodeEnum.POST_NOT_OPEN.getCode(), message);
    }

    private void unauthorized(HttpServletResponse response) throws Exception {
        write(response, HttpServletResponse.SC_UNAUTHORIZED, 0, "登录过期或未登录");
    }

    private void write(HttpServletResponse response, int httpStatus, int status, String message) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(httpStatus);
        Map<String, Object> result = new HashMap<>();
        result.put("status", status);
        result.put("message", message);
        result.put("timestamp", LocalDateTime.now().toString());
        PrintWriter writer = response.getWriter();
        writer.write(new ObjectMapper().writeValueAsString(result));
        writer.flush();
        writer.close();
    }
}
