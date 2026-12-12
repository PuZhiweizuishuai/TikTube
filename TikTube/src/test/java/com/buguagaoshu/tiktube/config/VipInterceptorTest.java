package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.cache.WebConfigCache;
import com.buguagaoshu.tiktube.enums.ReturnCodeEnum;
import com.buguagaoshu.tiktube.enums.RoleTypeEnum;
import com.buguagaoshu.tiktube.utils.IpUtil;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 投稿权限拦截器只管「投稿开关」，不能越权替 LoginInterceptor 做登录门禁。
 * 登录拦截器明确排除了 /api/article/**（游客可浏览），
 * 因此 GET /api/article/video/{id}、GET /api/article/text/{id} 等公开读接口必须放行。
 */
class VipInterceptorTest {

    private WebConfigCache webConfigCache;
    private VipInterceptor vipInterceptor;

    @BeforeEach
    void setUp() {
        webConfigCache = mock(WebConfigCache.class);
        IpUtil ipUtil = mock(IpUtil.class);
        when(ipUtil.getIpAddr(any(HttpServletRequest.class))).thenReturn("127.0.0.1");
        vipInterceptor = new VipInterceptor(ipUtil, webConfigCache);
    }

    private static MockHttpServletRequest request(String method, String servletPath) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, servletPath);
        request.setServletPath(servletPath);
        return request;
    }

    private static MockHttpServletRequest loggedIn(String method, String servletPath, String role) {
        MockHttpServletRequest request = request(method, servletPath);
        String jwt = JwtUtil.createJwt("user@tiktube.com", "1", role,
                System.currentTimeMillis() + 60_000, -1L);
        request.setCookies(new Cookie(WebConstant.COOKIE_TOKEN, jwt));
        return request;
    }

    private boolean preHandle(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        return vipInterceptor.preHandle(request, response, new Object());
    }

    private void useConfig(WebConfigData config) {
        when(webConfigCache.getWebConfigData()).thenReturn(config);
    }

    @Test
    void postApiPathsDoNotRegisterWildcardsForPublicReadApis() {
        List<String> paths = List.of(VipInterceptor.postApiPaths());
        assertTrue(paths.contains("/api/article/video"));
        assertTrue(paths.contains("/api/article/text"));
        // 这两个通配会把 GET /api/article/video/{id}、GET /api/article/text/{id}
        // 以及 POST /api/article/text/password 一起拖进投稿拦截器
        assertFalse(paths.contains("/api/article/video/**"));
        assertFalse(paths.contains("/api/article/text/**"));
        // 带路径变量的分片状态接口仍然要靠通配命中
        assertTrue(paths.contains("/api/upload/video/status"));
        assertTrue(paths.contains("/api/upload/video/status/**"));
    }

    @Test
    void anonymousPublicReadApisAreNotBlocked() throws Exception {
        for (String[] api : List.of(
                new String[]{"GET", "/api/article/video/6"},
                new String[]{"GET", "/api/article/text/6"},
                new String[]{"POST", "/api/article/text/password"},
                new String[]{"GET", "/api/article/edit/6"})) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertTrue(preHandle(request(api[0], api[1]), response), api[0] + " " + api[1] + " 应被放行");
            assertEquals(200, response.getStatus());
        }
    }

    @Test
    void anonymousPostApiIsStillBlocked() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(preHandle(request("POST", "/api/article/video"), response));
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("登录过期或未登录"));
    }

    @Test
    void normalUserPostIsStillRejectedWhenSwitchIsOff() throws Exception {
        useConfig(WebConfigData.defaultConfig());
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(preHandle(loggedIn("POST", "/api/article/video",
                RoleTypeEnum.USER.getRole()), response));
        // 业务状态码，前端投稿表单据此展示提示
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"status\":" + ReturnCodeEnum.POST_NOT_OPEN.getCode()));
    }

    @Test
    void vipBypassesPostSwitch() throws Exception {
        useConfig(WebConfigData.defaultConfig());
        assertTrue(preHandle(loggedIn("POST", "/api/article/video", RoleTypeEnum.VIP.getRole()),
                new MockHttpServletResponse()));
    }

    @Test
    void managePathFollowsMasterSwitchInsteadOfVideoSwitch() throws Exception {
        WebConfigData config = WebConfigData.defaultConfig();
        config.setOpenNormalUserPost(true);
        config.setOpenNormalUserPostVideo(false);
        useConfig(config);
        // 精确登记的 MANAGE 不能被 /api/article/video 的前缀兜底误判成 VIDEO
        assertTrue(preHandle(loggedIn("POST", "/api/article/video/update",
                RoleTypeEnum.USER.getRole()), new MockHttpServletResponse()));
        assertFalse(preHandle(loggedIn("POST", "/api/article/video",
                RoleTypeEnum.USER.getRole()), new MockHttpServletResponse()));
    }

    @Test
    void chunkStatusWithPathVariableIsStillGuarded() throws Exception {
        useConfig(WebConfigData.defaultConfig());
        assertFalse(preHandle(loggedIn("GET", "/api/upload/video/status/upload-1",
                RoleTypeEnum.USER.getRole()), new MockHttpServletResponse()));
    }
}
