package com.example.registration.repository;

import com.example.registration.entity.Activity;
import com.example.registration.enums.ActivityStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import javax.persistence.QueryHint;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ActivityRepository extends JpaRepository<Activity, Long> {
    List<Activity> findByStatusOrderByCreatedAtDesc(ActivityStatus status);
    List<Activity> findByStatusInOrderByCreatedAtDesc(List<ActivityStatus> statuses);
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Activity a WHERE a.id = :id")
    @QueryHints(@QueryHint(name = "javax.persistence.lock.timeout", value = "3000"))
    Optional<Activity> findByIdWithLock(@Param("id") Long id);
    
    @Query("SELECT a FROM Activity a WHERE a.status = :status " +
           "AND a.registrationStartTime <= :now AND a.registrationEndTime >= :now")
    List<Activity> findActiveActivities(@Param("status") ActivityStatus status, @Param("now") LocalDateTime now);
    
    boolean existsByIdAndStatus(Long id, ActivityStatus status);
}