package com.daytrace.domain.model;

import lombok.Getter;

/**
 * 账号状态，与 {@code sys_user.status} 的取值一一对应。
 *
 * <p>用枚举而不是裸 int：状态判断散落在认证、用户管理、审核等多个场景，
 * 裸 int 一旦写错（把 1 当成禁用）编译器不会报错，枚举不会。
 */
@Getter
public enum UserStatus {

    DISABLED(0, "禁用"),
    ACTIVE(1, "正常");

    private final int code;
    private final String label;

    UserStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public static UserStatus of(int code) {
        for (UserStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的账号状态: " + code);
    }
}
