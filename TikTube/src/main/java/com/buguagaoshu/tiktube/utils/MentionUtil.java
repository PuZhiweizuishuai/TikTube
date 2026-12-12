package com.buguagaoshu.tiktube.utils;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @提及（@用户）的统一解析规则，供后端通知解析、候选搜索与前端渲染共用。
 *
 * <p>参考 Community 项目的 MentionUtil：正文中形如 {@code @用户名} 的片段是一次提及，
 * 用户名由中英文/数字/下划线/连字符组成，长度 2~30。用户名含空格或标点时无法从正文里
 * 安全切分，这类用户不参与 @（候选列表里也不展示）。
 *
 * <p>正则里额外的前置字符判断用来排除 {@code a@b.com} 这类邮箱片段，避免误提及。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
public final class MentionUtil {

    /** 可 @ 的用户名形态，前后端保持一致 */
    private static final String NAME_SOURCE = "[\\p{L}\\p{N}_-]{2,30}";

    /** 正文中的提及：group(1) 是前置字符，group(2) 是用户名 */
    public static final Pattern PATTERN =
            Pattern.compile("(^|[^\\p{L}\\p{N}_@-])@(" + NAME_SOURCE + ")");

    public static final Pattern NAME_PATTERN = Pattern.compile("^" + NAME_SOURCE + "$");

    /** 单条内容最多通知的人数，防止刷屏式 @ 产生通知风暴 */
    public static final int MAX_NOTIFY = 5;

    /** 单次解析最多扫描的候选数量 */
    public static final int MAX_PARSE = MAX_NOTIFY * 4;

    /** 联想接口一次返回的最大候选数 */
    public static final int MAX_SUGGEST = 8;

    private MentionUtil() {
    }

    /** 从正文中提取被提及的用户名（去重、顺序稳定、有上限） */
    public static Set<String> extractNames(String text) {
        Set<String> names = new LinkedHashSet<>();
        if (text == null || text.isEmpty() || text.indexOf('@') < 0) {
            return names;
        }
        Matcher matcher = PATTERN.matcher(text);
        while (matcher.find() && names.size() < MAX_PARSE) {
            names.add(matcher.group(2));
        }
        return names;
    }

    /** 用户名是否可以被 @（长度与字符集符合解析规则） */
    public static boolean isMentionable(String name) {
        return name != null && NAME_PATTERN.matcher(name).matches();
    }
}
