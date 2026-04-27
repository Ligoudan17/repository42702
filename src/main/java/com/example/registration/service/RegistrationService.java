package com.example.registration.service;

import com.example.registration.common.ResultCode;
import com.example.registration.dto.RegistrationRequest;
import com.example.registration.entity.Activity;
import com.example.registration.entity.Registration;
import com.example.registration.entity.User;
import com.example.registration.enums.ActivityStatus;
import com.example.registration.enums.PaymentStatus;
import com.example.registration.enums.RegistrationStatus;
import com.example.registration.exception.BusinessException;
import com.example.registration.repository.ActivityRepository;
import com.example.registration.repository.RegistrationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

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

        final Long activityId = activity.getId();
        boolean[] stockReleased = {false};

        try {
            Activity lockedActivity = activityRepository.findByIdWithLock(activity.getId())
                    .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));

            if (lockedActivity.getCurrentParticipants() >= lockedActivity.getMaxParticipants()) {
                throw new BusinessException(ResultCode.ACTIVITY_FULL);
            }

            lockedActivity.setCurrentParticipants(lockedActivity.getCurrentParticipants() + 1);
            activityRepository.save(lockedActivity);

            Registration registration = createRegistration(currentUser, lockedActivity, request);

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    log.info("事务提交成功，活动 {} 报名成功", activityId);
                }

                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED && !stockReleased[0]) {
                        log.warn("事务回滚，补偿Redis库存，活动ID: {}", activityId);
                        releaseStockWithRedis(activityId);
                        stockReleased[0] = true;
                    }
                }
            });

            return registration;
        } catch (Exception e) {
            if (!stockReleased[0]) {
                log.error("报名失败，补偿Redis库存，活动ID: {}, 错误: {}", activityId, e.getMessage());
                releaseStockWithRedis(activityId);
                stockReleased[0] = true;
            }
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
        if (requirements == null || requirements.trim().isEmpty()) {
            return;
        }

        String userQualification = user.getQualificationInfo();
        if (userQualification == null || userQualification.trim().isEmpty()) {
            throw new BusinessException(ResultCode.QUALIFICATION_NOT_MET.getCode(),
                    "您还没有完善资格信息，请先完善个人信息");
        }

        Set<String> requiredQuals = parseQualifications(requirements);
        Set<String> userQuals = parseQualifications(userQualification);

        for (String required : requiredQuals) {
            if (!userQuals.contains(required)) {
                throw new BusinessException(ResultCode.QUALIFICATION_NOT_MET.getCode(),
                        "您缺少必要的资格: " + required);
            }
        }
    }

    private Set<String> parseQualifications(String qualifications) {
        if (qualifications == null || qualifications.trim().isEmpty()) {
            return new HashSet<>();
        }

        return Arrays.stream(qualifications.split("[,;\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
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

        if (activity.getFee() == null || activity.getFee().compareTo(BigDecimal.ZERO) <= 0) {
            registration.setPaymentStatus(PaymentStatus.PAID.getDescription());
        } else {
            registration.setPaymentStatus(PaymentStatus.PENDING.getDescription());
        }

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
                log.warn("获取Redis锁失败，活动ID: {}", activityId);
                return false;
            }

            try {
                String stockStr = stringRedisTemplate.opsForValue().get(stockKey);
                if (stockStr == null) {
                    Activity activity = activityRepository.findById(activityId).orElse(null);
                    if (activity == null) {
                        log.error("活动不存在，活动ID: {}", activityId);
                        return false;
                    }
                    int availableStock = activity.getMaxParticipants() - activity.getCurrentParticipants();
                    stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(availableStock));
                    stockStr = String.valueOf(availableStock);
                    log.info("初始化Redis库存缓存，活动ID: {}, 可用库存: {}", activityId, availableStock);
                }

                int stock = Integer.parseInt(stockStr);
                if (stock <= 0) {
                    log.warn("库存不足，活动ID: {}", activityId);
                    return false;
                }

                stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(stock - 1));
                log.info("Redis扣减库存成功，活动ID: {}, 剩余库存: {}", activityId, stock - 1);
                return true;
            } finally {
                String currentRequestId = stringRedisTemplate.opsForValue().get(lockKey);
                if (requestId.equals(currentRequestId)) {
                    stringRedisTemplate.delete(lockKey);
                }
            }
        } catch (Exception e) {
            log.error("Redis库存扣减失败，活动ID: {}, 错误: {}", activityId, e.getMessage(), e);
            return false;
        }
    }

    public void releaseStockWithRedis(Long activityId) {
        String stockKey = STOCK_KEY_PREFIX + activityId;
        String lockKey = LOCK_KEY_PREFIX + activityId;
        String requestId = UUID.randomUUID().toString();

        try {
            Boolean locked = stringRedisTemplate.opsForValue()
                    .setIfAbsent(lockKey, requestId, LOCK_TIMEOUT, TimeUnit.SECONDS);

            if (locked == null || !locked) {
                log.warn("释放库存时获取Redis锁失败，活动ID: {}", activityId);
                return;
            }

            try {
                String stockStr = stringRedisTemplate.opsForValue().get(stockKey);
                if (stockStr != null) {
                    int stock = Integer.parseInt(stockStr);
                    stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(stock + 1));
                    log.info("Redis释放库存成功，活动ID: {}, 恢复后库存: {}", activityId, stock + 1);
                } else {
                    log.warn("Redis库存键不存在，无法释放，活动ID: {}", activityId);
                }
            } finally {
                String currentRequestId = stringRedisTemplate.opsForValue().get(lockKey);
                if (requestId.equals(currentRequestId)) {
                    stringRedisTemplate.delete(lockKey);
                }
            }
        } catch (Exception e) {
            log.error("Redis库存释放失败，活动ID: {}, 错误: {}", activityId, e.getMessage(), e);
        }
    }

    public void initStockCache(Long activityId) {
        Activity activity = activityRepository.findById(activityId).orElse(null);
        if (activity != null) {
            String stockKey = STOCK_KEY_PREFIX + activityId;
            int availableStock = activity.getMaxParticipants() - activity.getCurrentParticipants();
            stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(availableStock));
            log.info("初始化活动库存缓存，活动ID: {}, 可用库存: {}", activityId, availableStock);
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

        String currentPaymentStatus = registration.getPaymentStatus();
        PaymentStatus paymentStatus = PaymentStatus.PAID;
        for (PaymentStatus ps : PaymentStatus.values()) {
            if (ps.getDescription().equals(currentPaymentStatus)) {
                paymentStatus = ps;
                break;
            }
        }

        if (paymentStatus == PaymentStatus.PAID &&
            registration.getFee() != null &&
            registration.getFee().compareTo(BigDecimal.ZERO) > 0) {
            log.info("开始处理退款，报名ID: {}, 金额: {}", registrationId, registration.getFee());
            registration.setPaymentStatus(PaymentStatus.REFUNDING.getDescription());
            registrationRepository.save(registration);

            boolean refundSuccess = processRefund(registration);
            if (refundSuccess) {
                registration.setPaymentStatus(PaymentStatus.REFUNDED.getDescription());
                log.info("退款成功，报名ID: {}", registrationId);
            } else {
                registration.setPaymentStatus(PaymentStatus.REFUND_FAILED.getDescription());
                log.error("退款失败，报名ID: {}", registrationId);
            }
        } else if (paymentStatus == PaymentStatus.PENDING) {
            registration.setPaymentStatus(PaymentStatus.CANCELLED.getDescription());
        }

        if (registration.getStatus() == RegistrationStatus.APPROVED) {
            activity.setCurrentParticipants(activity.getCurrentParticipants() - 1);
            activityRepository.save(activity);
            releaseStockWithRedis(activity.getId());
            log.info("释放名额，活动ID: {}, 原报名人数: {}", activity.getId(), activity.getCurrentParticipants() + 1);
        }

        registration.setStatus(RegistrationStatus.CANCELLED);
        return registrationRepository.save(registration);
    }

    private boolean processRefund(Registration registration) {
        log.info("模拟退款处理，报名ID: {}, 金额: {}, 用户: {}",
                registration.getId(), registration.getFee(), registration.getUser().getUsername());

        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("退款处理被中断");
        }

        return true;
    }

    @Transactional
    public void syncStockFromDatabase(Long activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new BusinessException(ResultCode.ACTIVITY_NOT_FOUND));

        int dbAvailable = activity.getMaxParticipants() - activity.getCurrentParticipants();
        String stockKey = STOCK_KEY_PREFIX + activityId;
        String redisStockStr = stringRedisTemplate.opsForValue().get(stockKey);

        if (redisStockStr != null) {
            int redisAvailable = Integer.parseInt(redisStockStr);
            if (redisAvailable != dbAvailable) {
                log.warn("库存不一致，活动ID: {}, 数据库可用: {}, Redis可用: {}",
                        activityId, dbAvailable, redisAvailable);
                stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(dbAvailable));
                log.info("已同步Redis库存，活动ID: {}, 修正为: {}", activityId, dbAvailable);
            }
        } else {
            stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(dbAvailable));
            log.info("初始化Redis库存，活动ID: {}, 库存: {}", activityId, dbAvailable);
        }
    }
}