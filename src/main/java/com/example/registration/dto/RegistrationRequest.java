package com.example.registration.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
public class RegistrationRequest {

    @NotNull(message = "活动ID不能为空")
    private Long activityId;

    private String realName;

    private String idCard;

    private String phone;

    private String email;

    private String additionalInfo;
}