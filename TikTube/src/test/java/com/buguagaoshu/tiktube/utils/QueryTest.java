package com.buguagaoshu.tiktube.utils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueryTest {

    private final Set<String> allowed = Set.of("create_time");

    private Map<String, Object> params(String sidx, String order) {
        Map<String, Object> params = new HashMap<>();
        params.put(Constant.ORDER_FIELD, sidx);
        params.put(Constant.ORDER, order);
        return params;
    }

    @Test
    void clientOrderFieldIsIgnoredWithoutWhitelist() {
        IPage<Object> page = new Query<>().getPage(params("create_time", "asc"));

        assertTrue(page.orders().isEmpty());
    }

    @Test
    void onlyWhitelistedOrderFieldReachesOrderBy() {
        // 未登记的列
        assertTrue(new Query<>().getPage(params("password", "asc"), null, false, allowed).orders().isEmpty());
        // 拼带额外内容的排序列
        assertTrue(new Query<>().getPage(params("create_time desc", "asc"), null, false, allowed).orders().isEmpty());

        List<OrderItem> orders = new Query<>().getPage(params("CREATE_TIME", "desc"), null, false, allowed).orders();
        assertEquals(1, orders.size());
        assertEquals("create_time", orders.get(0).getColumn());
        assertFalse(orders.get(0).isAsc());
    }

    @Test
    void integerAndLongPagingParamsAreAccepted() {
        // 历史 bug：内部调用方 put("limit", Integer) 被 (String) 强转抛 ClassCastException
        // 后静默吞掉，limit 退回默认 10（弹幕列表曾永远只拿到 10 条）
        Map<String, Object> intParams = new HashMap<>();
        intParams.put(Constant.PAGE, 2);
        intParams.put(Constant.LIMIT, 30);
        IPage<Object> page = new Query<>().getPage(intParams);
        assertEquals(2, page.getCurrent());
        assertEquals(30, page.getSize());

        Map<String, Object> longParams = new HashMap<>();
        longParams.put(Constant.PAGE, 3L);
        longParams.put(Constant.LIMIT, 20L);
        IPage<Object> longPage = new Query<>().getPage(longParams);
        assertEquals(3, longPage.getCurrent());
        assertEquals(20, longPage.getSize());

        // 非法值不抛异常，回退默认值
        Map<String, Object> badParams = new HashMap<>();
        badParams.put(Constant.PAGE, "abc");
        badParams.put(Constant.LIMIT, new Object());
        IPage<Object> badPage = new Query<>().getPage(badParams);
        assertEquals(1, badPage.getCurrent());
        assertEquals(10, badPage.getSize());
    }
}
