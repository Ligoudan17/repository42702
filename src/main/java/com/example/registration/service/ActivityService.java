package com.example.registration.service;

import com.example.registration.common.ResultCode;
import com.example.registration.dto.ActivityDTO;
import com.example.registration.entity.Activity;
import com.example.registration.entity.User;
import com.example.registration.enums.ActivityStatus;
import com.example.registration.enums.RegistrationStatus;
import com.example.registration.exception.BusinessException;
import com.example.registration.repository.ActivityRepository;
import com.example.registration.repository.RegistrationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final RegistrationRepository registrationRepository;
    private final UserService userService;

    @Transactional
    public Activity createActivity(ActivityDTO dto) {
        validateActivityTime(dto);

        Activity activity = new Activity();
        BeanUtils.copyProperties(dto, activity);
        activity.setStatus(ActivityStatus.DRAFT);
        activity.setCurrentParticipants(0);

        User currentUser = userService.getCurrentUser();
        activity.setCreatedBy(currentUser);

        return activityRepository.save(activity);
    }

    @Transactional
    public Activity updateActivity(Long id, ActivityDTO dto) {
        Activity activity = findById(id);

        if (activity.getStatus() == ActivityStatus.PUBLISHED) {
            LocalDateTime now = LocalDateTime.now();
            if (now.isAfter(activity.getRegistrationStartTime())) {
                throw new BusinessException("报名已开始，无法修改活动信息");
            }
        }

        validateActivityTime(dto);
        BeanUtils.copyProperties(dto, activity, "id", "status", "currentParticipants", "createdBy", "createdAt");

        return activityRepository.save(activity);
    }

    @Transactional
    public Activity publishActivity(Long id) {
        Activity activity = findById(id);

        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("只有草稿状态的活动可以发布");
        }

        validateActivityTime(activity);
        activity.setStatus(ActivityStatus.PUBLISHED);

        return activityRepository.save(activity);
    }

    @Transactional
    public Activity cancelActivity(Long id) {
        Activity activity = findById(id);

        if (activity.getStatus() == ActivityStatus.CANCELLED || activity.getStatus() == ActivityStatus.ENDED) {
            throw new BusinessException("活动已取消或已结束");
        }

        activity.setStatus(ActivityStatus.CANCELLED);
        return activityRepository.save(activity);
    }

    @Transactional
    public void deleteActivity(Long id) {
        Activity activity = findById(id);

        if (activity.getStatus() == ActivityStatus.PUBLISHED) {
            throw new BusinessException("已发布的活动无法删除，请先取消活动");
        }

        long registrationCount = registrationRepository.countByActivityIdAndStatusIn(
                id,
                Arrays.asList(RegistrationStatus.PENDING, RegistrationStatus.APPROVED)
        );

        if (registrationCount > 0) {
            throw new BusinessException("该活动已有报名记录，无法删除");
        }

        activityRepository.delete(activity);
    }

    public Activity findById(Long id) {
        return activityRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));
    }

    public List<Activity> getAllActivities() {
        return activityRepository.findAll();
    }

    public List<Activity> getPublishedActivities() {
        return activityRepository.findByStatusOrderByCreatedAtDesc(ActivityStatus.PUBLISHED);
    }

    public List<Activity> getActiveActivities() {
        LocalDateTime now = LocalDateTime.now();
        return activityRepository.findActiveActivities(ActivityStatus.PUBLISHED, now);
    }

    @Transactional
    public void updateCurrentParticipants(Long activityId, int delta) {
        Activity activity = activityRepository.findByIdWithLock(activityId)
                .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));

        int newCount = activity.getCurrentParticipants() + delta;
        if (newCount < 0) {
            throw new BusinessException("报名人数不能为负数");
        }
        if (newCount > activity.getMaxParticipants()) {
            throw new BusinessException(ResultCode.ACTIVITY_FULL);
        }

        activity.setCurrentParticipants(newCount);
        activityRepository.save(activity);
    }

    private void validateActivityTime(ActivityDTO dto) {
        LocalDateTime now = LocalDateTime.now();

        if (dto.getRegistrationStartTime().isBefore(now)) {
            throw new BusinessException("报名开始时间不能早于当前时间");
        }

        if (dto.getRegistrationEndTime().isBefore(dto.getRegistrationStartTime())) {
            throw new BusinessException("报名结束时间不能早于报名开始时间");
        }

        if (dto.getActivityStartTime().isBefore(dto.getRegistrationEndTime())) {
            throw new BusinessException("活动开始时间不能早于报名结束时间");
        }

        if (dto.getActivityEndTime().isBefore(dto.getActivityStartTime())) {
            throw new BusinessException("活动结束时间不能早于活动开始时间");
        }
    }

    private void validateActivityTime(Activity activity) {
        ActivityDTO dto = new ActivityDTO();
        dto.setRegistrationStartTime(activity.getRegistrationStartTime());
        dto.setRegistrationEndTime(activity.getRegistrationEndTime());
        dto.setActivityStartTime(activity.getActivityStartTime());
        dto.setActivityEndTime(activity.getActivityEndTime());
        validateActivityTime(dto);
    }
}