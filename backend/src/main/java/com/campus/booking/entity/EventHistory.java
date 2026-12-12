package com.campus.booking.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "event_history")
public class EventHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "action_type", nullable = false, length = 50)
    private String actionType;

    @Column(name = "previous_value", columnDefinition = "TEXT")
    private String previousValue;

    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actorUser;

    @Column(name = "actor_name", nullable = false, length = 150)
    private String actorName;

    @Column(name = "actor_role", nullable = false, length = 30)
    private String actorRole;

    @Column(columnDefinition = "TEXT")
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public EventHistory() {
    }

    public EventHistory(Booking booking, String actionType, String previousValue, String newValue,
                        User actorUser, String actorName, String actorRole, String reason) {
        this.booking = booking;
        this.actionType = actionType;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.actorUser = actorUser;
        this.actorName = actorName;
        this.actorRole = actorRole;
        this.reason = reason;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Booking getBooking() { return booking; }
    public String getActionType() { return actionType; }
    public String getPreviousValue() { return previousValue; }
    public String getNewValue() { return newValue; }
    public User getActorUser() { return actorUser; }
    public String getActorName() { return actorName; }
    public String getActorRole() { return actorRole; }
    public String getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
