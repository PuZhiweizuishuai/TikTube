package com.buguagaoshu.tiktube.config;

import com.buguagaoshu.tiktube.service.PermissionService;
import com.buguagaoshu.tiktube.support.RequirePermission;
import com.buguagaoshu.tiktube.utils.IpUtil;
import com.buguagaoshu.tiktube.utils.JwtUtil;
import com.buguagaoshu.tiktube.vo.UserPermissionSnapshot;
import com.buguagaoshu.tiktube.vo.UserRoleView;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 接口权限拦截器的核心约束：
 * 1. 声明了 @RequirePermission 的接口按权限码放行；
 * 2. /api/admin/** 下漏标的接口默认拒绝；
 * 3. 非管理接口漏标不影响既有业务。
 */
class PermissionInterceptorTest {

    private PermissionService permissionService;
    private PermissionInterceptor interceptor;

    @BeforeEach
    void setUp() {
        permissionService = mock(PermissionService.class);
        IpUtil ipUtil = mock(IpUtil.class);
        when(ipUtil.getIpAddr(any())).thenReturn("127.0.0.1");
        interceptor = new PermissionInterceptor(permissionService, ipUtil);
    }

    static class AnnotatedController {
        @RequirePermission("admin:role:view")
        public void view() {
        }
    }

    static class UploadController {
        @RequirePermission({"upload:file", "post:video"})
        public void upload() {
        }
    }

    @RequirePermission("admin:access")
    static class ClassAnnotatedController {
        public void view() {
        }
    }

    static class OpenController {
        public void view() {
        }
    }

    private static MockHttpServletRequest loggedInRequest(String servletPath) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", servletPath);
        request.setServletPath(servletPath);
        String jwt = JwtUtil.createJwt("admin@tiktube.com", "1", "ROLE_ADMIN",
                System.currentTimeMillis() + 60_000, -1L);
        request.setCookies(new Cookie(WebConstant.COOKIE_TOKEN, jwt));
        return request;
    }

    private static HandlerMethod handler(Object bean, String method) throws Exception {
        return new HandlerMethod(bean, bean.getClass().getMethod(method));
    }

    @Test
    void annotatedEndpointIsDeniedWithoutPermission() throws Exception {
        when(permissionService.snapshotOf(1L)).thenReturn(UserPermissionSnapshot.EMPTY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(
                loggedInRequest("/api/admin/role/list"), response,
                handler(new AnnotatedController(), "view")));
        assertEquals(403, response.getStatus());
    }

    @Test
    void annotatedEndpointIsAllowedWithPermission() throws Exception {
        when(permissionService.snapshotOf(1L)).thenReturn(new UserPermissionSnapshot(
                Set.of("admin:role:view"), List.<UserRoleView>of()));
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(
                loggedInRequest("/api/admin/role/list"), response,
                handler(new AnnotatedController(), "view")));
    }

    @Test
    void classLevelAnnotationIsAppliedToEveryMethod() throws Exception {
        when(permissionService.snapshotOf(1L)).thenReturn(new UserPermissionSnapshot(
                Set.of("admin:access"), List.<UserRoleView>of()));
        assertTrue(interceptor.preHandle(
                loggedInRequest("/api/admin/dashboard/overview"), new MockHttpServletResponse(),
                handler(new ClassAnnotatedController(), "view")));
    }

    @Test
    void anyOfMultiplePermissionsIsEnough() throws Exception {
        // 上传接口接受「文件上传」或对应投稿权限，满足任意一个即可
        when(permissionService.snapshotOf(1L)).thenReturn(new UserPermissionSnapshot(
                Set.of("post:video"), List.<UserRoleView>of()));
        assertTrue(interceptor.preHandle(
                loggedInRequest("/api/upload/video"), new MockHttpServletResponse(),
                handler(new UploadController(), "upload")));
    }

    @Test
    void unannotatedAdminEndpointIsDeniedByDefault() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(
                loggedInRequest("/api/admin/unknown"), response,
                handler(new OpenController(), "view")));
        assertEquals(403, response.getStatus());
    }

    @Test
    void unannotatedPublicEndpointIsAllowed() throws Exception {
        assertTrue(interceptor.preHandle(
                loggedInRequest("/api/article/video"), new MockHttpServletResponse(),
                handler(new OpenController(), "view")));
    }

    @Test
    void anonymousRequestToAnnotatedEndpointReturns401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/admin/role/list");
        request.setServletPath("/api/admin/role/list");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response,
                handler(new AnnotatedController(), "view")));
        assertEquals(401, response.getStatus());
    }
}
