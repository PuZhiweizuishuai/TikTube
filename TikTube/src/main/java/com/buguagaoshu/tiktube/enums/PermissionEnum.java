package com.buguagaoshu.tiktube.enums;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 权限点目录。
 *
 * <p>权限点由代码定义、启动时同步进 sys_permission 表：代码是权限的唯一事实来源，
 * 数据库只负责「哪个角色拥有哪些权限」。这样新增权限点时不需要手写 SQL，
 * 也不会出现数据库里堆积已经废弃的权限码。
 */
public enum PermissionEnum {

    // ==================== 管理中心入口 ====================
    ADMIN_ACCESS("admin:access", "进入管理中心", "管理中心", "MENU", 1, "管理后台入口权限"),

    // ==================== 数据概览 ====================
    DASHBOARD_VIEW("admin:dashboard:view", "查看数据概览", "数据概览", "MENU", 10, "管理后台首页统计数据"),

    // ==================== 系统运维 ====================
    SYSTEM_VIEW("admin:system:view", "查看运行状态", "系统运维", "MENU", 20, "查看服务器与运行状态"),
    SYSTEM_MANAGE("admin:system:manage", "执行运维操作", "系统运维", "BUTTON", 21, "刷新热门、同步数据、清理文件等"),

    // ==================== 邀请码 ====================
    INVITATION_VIEW("admin:invitation:view", "查看邀请码", "邀请码", "MENU", 30, "查看邀请码列表"),
    INVITATION_MANAGE("admin:invitation:manage", "创建邀请码", "邀请码", "BUTTON", 31, "生成新的邀请码"),

    // ==================== 内容审核 ====================
    EXAMINE_VIEW("admin:examine:view", "查看待审核内容", "内容审核", "MENU", 40, "查看待审核稿件列表"),
    EXAMINE_MANAGE("admin:examine:manage", "审核内容", "内容审核", "BUTTON", 41, "通过或驳回视频、评论、弹幕"),

    // ==================== 举报与意见 ====================
    OPINION_VIEW("admin:opinion:view", "查看举报与意见", "举报与意见", "MENU", 50, "查看用户举报、意见与申诉"),
    OPINION_MANAGE("admin:opinion:manage", "处理举报与意见", "举报与意见", "BUTTON", 51, "受理或回复用户反馈"),

    // ==================== 稿件管理 ====================
    ARTICLE_VIEW("admin:article:view", "查看全部稿件", "稿件管理", "MENU", 60, "查看全站稿件列表"),
    ARTICLE_MANAGE("admin:article:manage", "管理全部稿件", "稿件管理", "BUTTON", 61, "恢复或删除任意稿件"),

    // ==================== 文件管理 ====================
    FILE_VIEW("admin:file:view", "查看文件列表", "文件管理", "MENU", 70, "查看上传文件"),
    FILE_MANAGE("admin:file:manage", "管理文件", "文件管理", "BUTTON", 71, "删除或修改文件记录"),

    // ==================== 用户管理 ====================
    USER_VIEW("admin:user:view", "查看用户", "用户管理", "MENU", 80, "查看用户列表"),
    USER_ROLE("admin:user:role", "分配用户角色", "用户管理", "BUTTON", 81, "为用户绑定角色与有效期"),
    USER_MANAGE("admin:user:manage", "管理用户", "用户管理", "BUTTON", 82, "新增、封禁、重置密码"),

    // ==================== 评论管理 ====================
    COMMENT_VIEW("admin:comment:view", "查看评论", "评论管理", "MENU", 90, "查看全站评论"),
    COMMENT_MANAGE("admin:comment:manage", "管理评论", "评论管理", "BUTTON", 91, "屏蔽或恢复评论"),

    // ==================== 弹幕管理 ====================
    DANMAKU_VIEW("admin:danmaku:view", "查看弹幕", "弹幕管理", "MENU", 100, "查看全站弹幕"),
    DANMAKU_MANAGE("admin:danmaku:manage", "管理弹幕", "弹幕管理", "BUTTON", 101, "屏蔽或恢复弹幕"),

    // ==================== 广告公告 ====================
    ADS_VIEW("admin:ads:view", "查看广告公告", "广告公告", "MENU", 110, "查看广告与公告列表"),
    ADS_MANAGE("admin:ads:manage", "管理广告公告", "广告公告", "BUTTON", 111, "新增或修改广告公告"),

    // ==================== 分类管理 ====================
    CATEGORY_MANAGE("admin:category:manage", "管理分类", "分类管理", "MENU", 120, "新增、修改、删除分类"),

    // ==================== 存储管理 ====================
    OSS_VIEW("admin:oss:view", "查看存储配置", "存储管理", "MENU", 130, "查看对象存储配置"),
    OSS_MANAGE("admin:oss:manage", "管理存储配置", "存储管理", "BUTTON", 131, "新增、修改、删除对象存储配置"),

    // ==================== AI 模型 ====================
    AI_VIEW("admin:ai:view", "查看 AI 配置", "AI 模型", "MENU", 140, "查看 AI 模型与密钥配置"),
    AI_MANAGE("admin:ai:manage", "管理 AI 配置", "AI 模型", "BUTTON", 141, "新增、修改、删除 AI 配置"),

    // ==================== 网页设置 ====================
    SETTING_VIEW("admin:setting:view", "查看网页设置", "网页设置", "MENU", 150, "查看站点配置"),
    SETTING_MANAGE("admin:setting:manage", "修改网页设置", "网页设置", "BUTTON", 151, "保存站点配置"),

    // ==================== 角色权限 ====================
    ROLE_VIEW("admin:role:view", "查看角色权限", "角色权限", "MENU", 160, "查看角色与权限分配"),
    ROLE_MANAGE("admin:role:manage", "管理角色权限", "角色权限", "BUTTON", 161, "新增、修改、删除角色并分配权限"),

    // ==================== 前台能力 ====================
    POST_VIDEO("post:video", "投稿视频", "前台能力", "API", 900, "发布视频、上传视频与封面"),
    POST_ARTICLE("post:article", "投稿文章", "前台能力", "API", 901, "发布文章、上传正文素材与封面"),
    POST_MANAGE("post:manage", "管理自己的投稿", "前台能力", "API", 902, "修改、删除自己发布的投稿"),
    UPLOAD_FILE("upload:file", "文件上传", "前台能力", "API", 903, "上传投稿视频、图片等素材；拥有对应投稿权限的角色也可上传"),
    UPLOAD_PROFILE("upload:profile", "个人资料图片上传", "前台能力", "API", 904, "上传头像与个人主页顶部图片，普通用户默认开启"),
    CONTENT_MANAGE_ANY("content:manage:any", "管理全部内容", "前台能力", "API", 905, "审核、删除任意内容，查看隐藏内容"),
    COMMENT_MANAGE_ANY("comment:manage:any", "管理全部评论", "前台能力", "API", 906, "置顶、屏蔽、删除任意用户评论"),
    ;

    private final String code;
    private final String name;
    private final String module;
    private final String type;
    private final int sort;
    private final String description;

    PermissionEnum(String code, String name, String module, String type, int sort, String description) {
        this.code = code;
        this.name = name;
        this.module = module;
        this.type = type;
        this.sort = sort;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getModule() {
        return module;
    }

    public String getType() {
        return type;
    }

    public int getSort() {
        return sort;
    }

    public String getDescription() {
        return description;
    }

    private static final Map<String, PermissionEnum> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toMap(PermissionEnum::getCode, e -> e,
                    (a, b) -> a, LinkedHashMap::new));

    public static PermissionEnum byCode(String code) {
        return BY_CODE.get(code);
    }

    /**
     * 全部权限码。超级管理员（ROLE_ADMIN）隐式拥有这里的所有权限，
     * 新增权限点后无需再回库补授权记录。
     */
    public static Set<String> allCodes() {
        return BY_CODE.keySet();
    }

    public static List<PermissionEnum> all() {
        return List.copyOf(BY_CODE.values());
    }
}
