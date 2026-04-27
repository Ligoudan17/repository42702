package com.example.registration.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RoleEnum {
    ROLE_USER("ROLE_USER", "普通用户"),
    ROLE_ADMIN("ROLE_ADMIN", "管理员");

    private final String code;
    private final String description;

    public static RoleEnum fromCode(String code) {
        for (RoleEnum role : values()) {
            if (role.getCode().equals(code)) {
                return role;
            }
        }
        return null;
    }
}