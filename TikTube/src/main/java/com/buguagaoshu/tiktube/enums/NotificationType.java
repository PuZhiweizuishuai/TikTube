package com.buguagaoshu.tiktube.enums;

import com.buguagaoshu.tiktube.utils.MyStringUtils;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @create 2025-04-18
 */
public enum NotificationType {
    // 消息类型
    REPLY_POST(0, "回复帖子"),
    REPLY_COMMENT(1, "回复评论"),
    LIKE_POST(2, "点赞帖子"),
    LIKE_COMMENT(3, "点赞评论"),
    MENTION(4, "提及我的"),
    // 不知道还有啥类型，先空着吧
    // 管理员发布的通知，如稿件被删除，稿件审核通过，账号消息等等
    SYSTEM(10, "系统通知"),
    ACCUSATION(11, "举报"),

    // 消息状态
    READ(1,"已读"),
    UNREAD(0, "未读")
    ;
    int type;
    String message;

    /**
     * 稿件标题与审核意见都是用户可控文本，会被拼进 linkMessage 这类按富文本渲染的字段，
     * 必须转义后再拼接，否则作者可以用标题在别人的通知里注入脚本
     */
    private static final int TITLE_MAX_LENGTH = 100;
    private static final int MESSAGE_MAX_LENGTH = 200;

    NotificationType(int type, String message) {
        this.type = type;
        this.message = message;
    }

    public int getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }


    public static String createExamineContent(String title, int type, String message) {
        return "你发布的稿件《" +
                MyStringUtils.safeTextForRichMessage(title, TITLE_MAX_LENGTH) +
                "》因为：" +
                ExamineTypeEnum.getMsg(type) + "," + MyStringUtils.safeTextForRichMessage(message, MESSAGE_MAX_LENGTH) +
                " 未通过审核，建议您：修改后再发布。";
    }


    public static String createExamineLink(String title, Long id) {
        return "<a href=\"/studio/upload?edit=" + id + "\">"
                + MyStringUtils.safeTextForRichMessage(title, TITLE_MAX_LENGTH) + "</a>";
    }

    public static String createExaminePassContent(String title) {
        return "你的稿件 《" + MyStringUtils.safeTextForRichMessage(title, TITLE_MAX_LENGTH)
                + "》 已通过审核，现在所有人都能看见你的稿件了";
    }
}
