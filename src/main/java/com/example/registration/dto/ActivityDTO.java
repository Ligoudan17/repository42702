package com.example.registration.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActivityDTO {

    private Long id;

    @NotBlank(message = "活动标题不能为空")
    private String title;

    private String description;

    @NotNull(message = "报名开始时间不能为空")
    private LocalDateTime registrationStartTime;

    @NotNull(message = "报名结束时间不能为空")
    private LocalDateTime registrationEndTime;

    @NotNull(message = "活动开始时间不能为空")
    private LocalDateTime activityStartTime;

    @NotNull(message = "活动结束时间不能为空")
    private LocalDateTime activityEndTime;

    private String location;

    @NotNull(message = "人数上限不能为空")
    private Integer maxParticipants;

    private BigDecimal fee = BigDecimal.ZERO;

    private String qualificationRequirements;

    private String organizer;

    private Boolean requiresApproval = false;

    private String requiredFields;
}