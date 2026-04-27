package com.example.registration.controller;

import com.example.registration.common.Result;
import com.example.registration.dto.RegistrationRequest;
import com.example.registration.entity.Registration;
import com.example.registration.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Tag(name = "报名管理", description = "在线报名、报名查询、审核等接口")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;

    @Operation(summary = "在线报名（使用Redis防止超卖）")
    @PostMapping("/registrations")
    public Result<Registration> register(@Valid @RequestBody RegistrationRequest request) {
        Registration registration = registrationService.register(request);
        return Result.success(registration);
    }

    @Operation(summary = "在线报名（使用数据库行锁防止超卖）")
    @PostMapping("/registrations/db-lock")
    public Result<Registration> registerWithDbLock(@Valid @RequestBody RegistrationRequest request) {
        Registration registration = registrationService.registerWithDbLock(request);
        return Result.success(registration);
    }

    @Operation(summary = "获取我的报名记录")
    @GetMapping("/registrations/my")
    public Result<List<Registration>> getMyRegistrations() {
        List<Registration> registrations = registrationService.getMyRegistrations();
        return Result.success(registrations);
    }

    @Operation(summary = "获取报名详情")
    @GetMapping("/registrations/{id}")
    public Result<Registration> getRegistrationById(@PathVariable Long id) {
        Registration registration = registrationService.findById(id);
        return Result.success(registration);
    }

    @Operation(summary = "取消报名")
    @PostMapping("/registrations/{id}/cancel")
    public Result<Registration> cancelRegistration(@PathVariable Long id) {
        Registration registration = registrationService.cancelRegistration(id);
        return Result.success(registration);
    }

    @Operation(summary = "获取活动的所有报名记录（管理员）")
    @GetMapping("/admin/activities/{activityId}/registrations")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Registration>> getRegistrationsByActivity(@PathVariable Long activityId) {
        List<Registration> registrations = registrationService.getRegistrationsByActivity(activityId);
        return Result.success(registrations);
    }

    @Operation(summary = "获取活动的待审核报名记录（管理员）")
    @GetMapping("/admin/activities/{activityId}/registrations/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Registration>> getPendingRegistrations(@PathVariable Long activityId) {
        List<Registration> registrations = registrationService.getPendingRegistrations(activityId);
        return Result.success(registrations);
    }

    @Operation(summary = "审核通过报名（管理员）")
    @PostMapping("/admin/registrations/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Registration> approveRegistration(@PathVariable Long id,
                                                     @RequestParam(required = false) String remark) {
        Registration registration = registrationService.approveRegistration(id, remark);
        return Result.success(registration);
    }

    @Operation(summary = "审核拒绝报名（管理员）")
    @PostMapping("/admin/registrations/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Registration> rejectRegistration(@PathVariable Long id,
                                                    @RequestParam(required = false) String remark) {
        Registration registration = registrationService.rejectRegistration(id, remark);
        return Result.success(registration);
    }

    @Operation(summary = "初始化活动库存缓存（管理员）")
    @PostMapping("/admin/activities/{activityId}/init-stock")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> initStockCache(@PathVariable Long activityId) {
        registrationService.initStockCache(activityId);
        return Result.success();
    }

    @Operation(summary = "同步库存（从数据库同步到Redis，管理员）")
    @PostMapping("/admin/activities/{activityId}/sync-stock")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> syncStockFromDatabase(@PathVariable Long activityId) {
        registrationService.syncStockFromDatabase(activityId);
        return Result.success();
    }
}