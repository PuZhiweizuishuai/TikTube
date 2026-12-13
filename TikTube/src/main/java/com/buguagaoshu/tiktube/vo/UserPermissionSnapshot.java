package com.buguagaoshu.tiktube.vo;

import java.util.List;
import java.util.Set;

/**
 * 用户当前生效的角色与权限快照
 */
public record UserPermissionSnapshot(Set<String> permissions, List<UserRoleView> roles) {

    public static final UserPermissionSnapshot EMPTY =
            new UserPermissionSnapshot(Set.of(), List.of());

    /**
     * 是否拥有指定权限码
     */
    public boolean has(String code) {
        return code != null && permissions.contains(code);
    }

    public boolean hasAny(String... codes) {
        if (codes == null) {
            return false;
        }
        for (String code : codes) {
            if (has(code)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAll(String... codes) {
        if (codes == null || codes.length == 0) {
            return false;
        }
        for (String code : codes) {
            if (!has(code)) {
                return false;
            }
        }
        return true;
    }
}
