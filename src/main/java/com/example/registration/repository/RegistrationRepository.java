package com.example.registration.repository;

import com.example.registration.entity.Activity;
import com.example.registration.entity.Registration;
import com.example.registration.entity.User;
import com.example.registration.enums.RegistrationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import javax.persistence.QueryHint;
import java.util.List;
import java.util.Optional;

@Repository
public interface RegistrationRepository extends JpaRepository<Registration, Long> {
    Optional<Registration> findByUserAndActivity(User user, Activity activity);
    List<Registration> findByUserOrderByCreatedAtDesc(User user);
    List<Registration> findByActivityOrderByCreatedAtDesc(Activity activity);
    List<Registration> findByActivityIdOrderByCreatedAtDesc(Long activityId);
    List<Registration> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, RegistrationStatus status);
    List<Registration> findByActivityIdAndStatusOrderByCreatedAtDesc(Long activityId, RegistrationStatus status);
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Registration r WHERE r.id = :id")
    @QueryHints(@QueryHint(name = "javax.persistence.lock.timeout", value = "3000"))
    Optional<Registration> findByIdWithLock(@Param("id") Long id);
    
    boolean existsByUserAndActivity(User user, Activity activity);
    boolean existsByUserIdAndActivityId(Long userId, Long activityId);
    
    @Query("SELECT COUNT(r) FROM Registration r WHERE r.activity.id = :activityId AND r.status IN :statuses")
    long countByActivityIdAndStatusIn(@Param("activityId") Long activityId, @Param("statuses") List<RegistrationStatus> statuses);
}