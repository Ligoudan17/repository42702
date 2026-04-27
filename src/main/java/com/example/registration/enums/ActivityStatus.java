package com.example.registration.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ActivityStatus {
    DRAFT(0, "草稿"),
    PUBLISHED(1, "已发布"),
    ENDED(2, "已结束"),
    CANCELLED(3, "已取消");

    private final Integer code;
    private final String description;

    public static ActivityStatus fromCode(Integer code) {
        for (ActivityStatus status : values()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        return null;
    }
}