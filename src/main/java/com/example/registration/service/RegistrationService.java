package com.example.registration.service;

import com.example.registration.common.ResultCode;
import com.example.registration.dto.RegistrationRequest;
import com.example.registration.entity.Activity;
import com.example.registration.entity.Registration;
import com.example.registration.entity.User;
import com.example.registration.enums.ActivityStatus;
import com.example.registration.enums.RegistrationStatus;
import com.example.registration.exception.BusinessException;
import com.example.registration.repository.ActivityRepository;
import com.example.registration.repository.RegistrationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final RegistrationRepository registrationRepository;
    private final ActivityRepository activityRepository;
    private final UserService userService;
    private final StringRedisTemplate stringRedisTemplate;

    private static final String STOCK_KEY_PREFIX = "activity:stock:";
    private static final String LOCK_KEY_PREFIX = "activity:lock:";
    private static final long LOCK_TIMEOUT = 10;

    @Transactional
    public Registration register(RegistrationRequest request) {
        User currentUser = userService.getCurrentUser();
        Activity activity = activityRepository.findById(request.getActivityId())
                .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));

        validateRegistrationEligibility(currentUser, activity, request);

        if (registrationRepository.existsByUserIdAndActivityId(currentUser.getId(), activity.getId())) {
            throw new BusinessException(ResultCode.ALREADY_REGISTERED);
        }

        boolean stockReserved = reserveStockWithRedis(activity.getId());
        if (!stockReserved) {
            throw new BusinessException(ResultCode.ACTIVITY_FULL);
        }

        try {
            return createRegistration(currentUser, activity, request);
        } catch (Exception e) {
            releaseStockWithRedis(activity.getId());
            throw e;
        }
    }

    @Transactional
    public Registration registerWithDbLock(RegistrationRequest request) {
        User currentUser = userService.getCurrentUser();
        Activity activity = activityRepository.findByIdWithLock(request.getActivityId())
                .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));

        validateRegistrationEligibility(currentUser, activity, request);

        if (registrationRepository.existsByUserIdAndActivityId(currentUser.getId(), activity.getId())) {
            throw new BusinessException(ResultCode.ALREADY_REGISTERED);
        }

        if (activity.getCurrentParticipants() >= activity.getMaxParticipants()) {
            throw new BusinessException(ResultCode.ACTIVITY_FULL);
        }

        activity.setCurrentParticipants(activity.getCurrentParticipants() + 1);
        activityRepository.save(activity);

        return createRegistration(currentUser, activity, request);
    }

    private void validateRegistrationEligibility(User user, Activity activity, RegistrationRequest request) {
        if (activity.getStatus() != ActivityStatus.PUBLISHED) {
            throw new BusinessException("活动未发布，无法报名");
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(activity.getRegistrationStartTime())) {
            throw new BusinessException(ResultCode.ACTIVITY_NOT_STARTED);
        }
        if (now.isAfter(activity.getRegistrationEndTime())) {
            throw new BusinessException(ResultCode.ACTIVITY_ENDED);
        }

        validateQualificationRequirements(user, activity);
    }

    private void validateQualificationRequirements(User user, Activity activity) {
        String requirements = activity.getQualificationRequirements();
        if (requirements == null || requirements.isEmpty()) {
            return;
        }

        String userQualification = user.getQualificationInfo();
        if (userQualification == null || userQualification.isEmpty()) {
            throw new BusinessException(ResultCode.QUALIFICATION_NOT_MET.getCode(),
                    "您还没有完善资格信息，请先完善个人信息");
        }

        String[] requiredQuals = requirements.split(",");
        String[] userQuals = userQualification.split(",");

        for (String required : requiredQuals) {
            boolean found = false;
            for (String userQual : userQuals) {
                if (required.trim().equals(userQual.trim())) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new BusinessException(ResultCode.QUALIFICATION_NOT_MET.getCode(),
                        "您缺少必要的资格: " + required.trim());
            }
        }
    }

    private Registration createRegistration(User user, Activity activity, RegistrationRequest request) {
        Registration registration = new Registration();
        registration.setUser(user);
        registration.setActivity(activity);

        registration.setRealName(request.getRealName() != null ? request.getRealName() : user.getRealName());
        registration.setIdCard(request.getIdCard() != null ? request.getIdCard() : user.getIdCard());
        registration.setPhone(request.getPhone() != null ? request.getPhone() : user.getPhone());
        registration.setEmail(request.getEmail() != null ? request.getEmail() : user.getEmail());
        registration.setAdditionalInfo(request.getAdditionalInfo());
        registration.setFee(activity.getFee());

        if (activity.getRequiresApproval()) {
            registration.setStatus(RegistrationStatus.PENDING);
        } else {
            registration.setStatus(RegistrationStatus.APPROVED);
            registration.setVoucherCode(generateVoucherCode());
        }

        return registrationRepository.save(registration);
    }

    private String generateVoucherCode() {
        return "VC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    public boolean reserveStockWithRedis(Long activityId) {
        String stockKey = STOCK_KEY_PREFIX + activityId;
        String lockKey = LOCK_KEY_PREFIX + activityId;
        String requestId = UUID.randomUUID().toString();

        try {
            Boolean locked = stringRedisTemplate.opsForValue()
                    .setIfAbsent(lockKey, requestId, LOCK_TIMEOUT, TimeUnit.SECONDS);

            if (locked == null || !locked) {
                return false;
            }

            try {
                String stockStr = stringRedisTemplate.opsForValue().get(stockKey);
                if (stockStr == null) {
                    Activity activity = activityRepository.findById(activityId).orElse(null);
                    if (activity == null) {
                        return false;
                    }
                    int availableStock = activity.getMaxParticipants() - activity.getCurrentParticipants();
                    stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(availableStock));
                    stockStr = String.valueOf(availableStock);
                }

                int stock = Integer.parseInt(stockStr);
                if (stock <= 0) {
                    return false;
                }

                stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(stock - 1));
                return true;
            } finally {
                String currentRequestId = stringRedisTemplate.opsForValue().get(lockKey);
                if (requestId.equals(currentRequestId)) {
                    stringRedisTemplate.delete(lockKey);
                }
            }
        } catch (Exception e) {
            log.error("Redis库存扣减失败", e);
            return false;
        }
    }

    public void releaseStockWithRedis(Long activityId) {
        String stockKey = STOCK_KEY_PREFIX + activityId;
        try {
            String stockStr = stringRedisTemplate.opsForValue().get(stockKey);
            if (stockStr != null) {
                int stock = Integer.parseInt(stockStr);
                stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(stock + 1));
            }
        } catch (Exception e) {
            log.error("Redis库存释放失败", e);
        }
    }

    public void initStockCache(Long activityId) {
        Activity activity = activityRepository.findById(activityId).orElse(null);
        if (activity != null) {
            String stockKey = STOCK_KEY_PREFIX + activityId;
            int availableStock = activity.getMaxParticipants() - activity.getCurrentParticipants();
            stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(availableStock));
        }
    }

    public Registration findById(Long id) {
        return registrationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ResultCode.REGISTRATION_NOT_FOUND));
    }

    public List<Registration> getMyRegistrations() {
        User currentUser = userService.getCurrentUser();
        return registrationRepository.findByUserOrderByCreatedAtDesc(currentUser);
    }

    public List<Registration> getRegistrationsByActivity(Long activityId) {
        return registrationRepository.findByActivityIdOrderByCreatedAtDesc(activityId);
    }

    public List<Registration> getPendingRegistrations(Long activityId) {
        return registrationRepository.findByActivityIdAndStatusOrderByCreatedAtDesc(activityId, RegistrationStatus.PENDING);
    }

    @Transactional
    public Registration approveRegistration(Long registrationId, String remark) {
        Registration registration = registrationRepository.findByIdWithLock(registrationId)
                .orElseThrow(() -> new BusinessException(ResultCode.REGISTRATION_NOT_FOUND));

        if (registration.getStatus() != RegistrationStatus.PENDING) {
            throw new BusinessException(ResultCode.REGISTRATION_ALREADY_APPROVED);
        }

        User currentUser = userService.getCurrentUser();
        registration.setStatus(RegistrationStatus.APPROVED);
        registration.setApprovedBy(currentUser);
        registration.setApprovalRemark(remark);
        registration.setApprovedAt(LocalDateTime.now());
        registration.setVoucherCode(generateVoucherCode());

        return registrationRepository.save(registration);
    }

    @Transactional
    public Registration rejectRegistration(Long registrationId, String remark) {
        Registration registration = registrationRepository.findByIdWithLock(registrationId)
                .orElseThrow(() -> new BusinessException(ResultCode.REGISTRATION_NOT_FOUND));

        if (registration.getStatus() != RegistrationStatus.PENDING) {
            throw new BusinessException(ResultCode.REGISTRATION_ALREADY_APPROVED);
        }

        User currentUser = userService.getCurrentUser();
        registration.setStatus(RegistrationStatus.REJECTED);
        registration.setApprovedBy(currentUser);
        registration.setApprovalRemark(remark);
        registration.setApprovedAt(LocalDateTime.now());

        Activity activity = registration.getActivity();
        activity.setCurrentParticipants(activity.getCurrentParticipants() - 1);
        activityRepository.save(activity);

        releaseStockWithRedis(activity.getId());

        return registrationRepository.save(registration);
    }

    @Transactional
    public Registration cancelRegistration(Long registrationId) {
        Registration registration = registrationRepository.findByIdWithLock(registrationId)
                .orElseThrow(() -> new BusinessException(ResultCode.REGISTRATION_NOT_FOUND));

        User currentUser = userService.getCurrentUser();
        if (!registration.getUser().getId().equals(currentUser.getId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        if (registration.getStatus() == RegistrationStatus.CANCELLED ||
            registration.getStatus() == RegistrationStatus.REJECTED) {
            throw new BusinessException(ResultCode.REGISTRATION_CANNOT_CANCEL);
        }

        Activity activity = registration.getActivity();
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(activity.getActivityStartTime())) {
            throw new BusinessException(ResultCode.REGISTRATION_CANNOT_CANCEL.getCode(),
                    "活动已开始，无法取消报名");
        }

        if (registration.getStatus() == RegistrationStatus.APPROVED) {
            activity.setCurrentParticipants(activity.getCurrentParticipants() - 1);
            activityRepository.save(activity);
            releaseStockWithRedis(activity.getId());
        }

        registration.setStatus(RegistrationStatus.CANCELLED);
        return registrationRepository.save(registration);
    }
}