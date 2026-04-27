package com.example.registration.controller;

import com.example.registration.common.Result;
import com.example.registration.dto.ActivityDTO;
import com.example.registration.entity.Activity;
import com.example.registration.service.ActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Tag(name = "活动管理", description = "活动发布、查询、修改等接口")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    @Operation(summary = "获取所有活动（管理员）")
    @GetMapping("/admin/activities")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Activity>> getAllActivities() {
        List<Activity> activities = activityService.getAllActivities();
        return Result.success(activities);
    }

    @Operation(summary = "创建活动（管理员）")
    @PostMapping("/admin/activities")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Activity> createActivity(@Valid @RequestBody ActivityDTO dto) {
        Activity activity = activityService.createActivity(dto);
        return Result.success(activity);
    }

    @Operation(summary = "更新活动（管理员）")
    @PutMapping("/admin/activities/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Activity> updateActivity(@PathVariable Long id, @Valid @RequestBody ActivityDTO dto) {
        Activity activity = activityService.updateActivity(id, dto);
        return Result.success(activity);
    }

    @Operation(summary = "发布活动（管理员）")
    @PostMapping("/admin/activities/{id}/publish")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Activity> publishActivity(@PathVariable Long id) {
        Activity activity = activityService.publishActivity(id);
        return Result.success(activity);
    }

    @Operation(summary = "取消活动（管理员）")
    @PostMapping("/admin/activities/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Activity> cancelActivity(@PathVariable Long id) {
        Activity activity = activityService.cancelActivity(id);
        return Result.success(activity);
    }

    @Operation(summary = "删除活动（管理员）")
    @DeleteMapping("/admin/activities/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteActivity(@PathVariable Long id) {
        activityService.deleteActivity(id);
        return Result.success();
    }

    @Operation(summary = "获取活动详情")
    @GetMapping("/activities/{id}")
    public Result<Activity> getActivityById(@PathVariable Long id) {
        Activity activity = activityService.findById(id);
        return Result.success(activity);
    }

    @Operation(summary = "获取已发布的活动列表")
    @GetMapping("/activities")
    public Result<List<Activity>> getPublishedActivities() {
        List<Activity> activities = activityService.getPublishedActivities();
        return Result.success(activities);
    }

    @Operation(summary = "获取正在报名的活动列表")
    @GetMapping("/activities/active")
    public Result<List<Activity>> getActiveActivities() {
        List<Activity> activities = activityService.getActiveActivities();
        return Result.success(activities);
    }
}