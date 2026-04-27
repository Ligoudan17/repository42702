package com.example.registration.entity;

import com.example.registration.enums.ActivityStatus;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "activities")
public class Activity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private LocalDateTime registrationStartTime;

    @Column(nullable = false)
    private LocalDateTime registrationEndTime;

    @Column(nullable = false)
    private LocalDateTime activityStartTime;

    @Column(nullable = false)
    private LocalDateTime activityEndTime;

    @Column(length = 200)
    private String location;

    @Column(nullable = false)
    private Integer maxParticipants;

    @Column(nullable = false)
    private Integer currentParticipants = 0;

    @Column(precision = 10, scale = 2)
    private BigDecimal fee = BigDecimal.ZERO;

    @Column(length = 500)
    private String qualificationRequirements;

    @Column(length = 200)
    private String organizer;

    @Column(nullable = false)
    private Boolean requiresApproval = false;

    @Column(length = 500)
    private String requiredFields;

    @Enumerated(EnumType.ORDINAL)
    @Column(nullable = false)
    private ActivityStatus status = ActivityStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Version
    private Long version;
}