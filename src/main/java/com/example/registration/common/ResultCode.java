package com.example.registration.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ResultCode {
    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未授权，请登录"),
    FORBIDDEN(403, "权限不足"),
    NOT_FOUND(404, "资源不存在"),
    INTERNAL_SERVER_ERROR(500, "服务器内部错误"),
    
    USER_NOT_FOUND(1001, "用户不存在"),
    USER_ALREADY_EXISTS(1002, "用户已存在"),
    PASSWORD_ERROR(1003, "密码错误"),
    ACCOUNT_DISABLED(1004, "账号已被禁用"),
    
    ACTIVITY_NOT_FOUND(2001, "活动不存在"),
    ACTIVITY_NOT_STARTED(2002, "活动报名尚未开始"),
    ACTIVITY_ENDED(2003, "活动报名已结束"),
    ACTIVITY_FULL(2004, "活动名额已满"),
    ALREADY_REGISTERED(2005, "您已报名该活动"),
    QUALIFICATION_NOT_MET(2006, "不符合报名资格要求"),
    
    REGISTRATION_NOT_FOUND(3001, "报名记录不存在"),
    REGISTRATION_CANNOT_CANCEL(3002, "该报名无法取消"),
    REGISTRATION_ALREADY_APPROVED(3003, "报名已审核，无法修改"),
    
    INSUFFICIENT_STOCK(4001, "库存不足"),
    CONCURRENT_CONFLICT(4002, "操作冲突，请稍后重试");

    private final Integer code;
    private final String message;
}