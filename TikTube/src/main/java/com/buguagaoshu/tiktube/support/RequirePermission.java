package com.buguagaoshu.tiktube.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口权限声明。
 *
 * <p>标注在控制器类或方法上，由 {@code PermissionInterceptor} 统一校验当前用户是否拥有对应权限码。
 * 方法上的注解优先于类上的注解；同一个注解内多个权限码默认满足任意一个即可。
 *
 * <p>/api/admin/** 下的接口必须显式声明权限：漏标等价于拒绝访问，
 * 避免新增管理接口时忘记加权限而默认对外开放。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /**
     * 权限码，例如 admin:user:view
     */
    String[] value();

    /**
     * 多个权限码之间的逻辑关系
     */
    Logical logical() default Logical.ANY;

    enum Logical {
        /**
         * 满足任意一个权限即可
         */
        ANY,
        /**
         * 必须同时拥有全部权限
         */
        ALL
    }
}
