package com.buguagaoshu.tiktube.utils;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @提及解析规则：与 Community 的 MentionUtilTest 同口径，重点防「邮箱误伤」与「带空格昵称」。
 */
class MentionUtilTest {

    @Test
    void extractsPlainMention() {
        assertEquals(Set.of("admin"), MentionUtil.extractNames("你好 @admin 请看这里"));
    }

    @Test
    void extractsChineseAndMixedNames() {
        assertEquals(Set.of("张三", "test_3", "a-b"),
                MentionUtil.extractNames("@张三 @test_3 和 @a-b 都来了"));
    }

    @Test
    void doesNotTreatEmailAsMention() {
        assertTrue(MentionUtil.extractNames("联系我 a@b.com 或 foo@bar.org").isEmpty());
    }

    @Test
    void ignoresTooShortName() {
        assertTrue(MentionUtil.extractNames("hi @a").isEmpty());
    }

    @Test
    void deduplicatesAndKeepsOrder() {
        assertEquals(Set.of("admin", "test"),
                MentionUtil.extractNames("@admin @test @admin"));
    }

    @Test
    void mentionableOnlyAllowsSafeNames() {
        assertTrue(MentionUtil.isMentionable("test3"));
        assertTrue(MentionUtil.isMentionable("张三"));
        assertTrue(MentionUtil.isMentionable("a-b_2"));
        assertFalse(MentionUtil.isMentionable("a b"));
        assertFalse(MentionUtil.isMentionable("a"));
        assertFalse(MentionUtil.isMentionable("name!"));
        assertFalse(MentionUtil.isMentionable(null));
    }
}
