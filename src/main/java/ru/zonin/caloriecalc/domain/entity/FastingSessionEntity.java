package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

/**
 * JPA-сущность состояния таймера интервального голодания пользователя (таблица {@code fasting_sessions}).
 */
@Entity
@Table(name = "fasting_sessions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_fasting_user", columnNames = "user_id")
})
public class FastingSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    @Column(nullable = false, length = 16)
    private String protocol = "16:8";

    @Column(name = "fasting_hours", nullable = false)
    private int fastingHours = 16;

    @Column(name = "eating_hours", nullable = false)
    private int eatingHours = 8;

    @Column(name = "is_active", nullable = false)
    private boolean active = false;

    @Column(name = "started_at_epoch_ms")
    private Long startedAtEpochMs;

    public FastingSessionEntity() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getProtocol() { return protocol; }
    public void setProtocol(String protocol) { this.protocol = protocol; }

    public int getFastingHours() { return fastingHours; }
    public void setFastingHours(int fastingHours) { this.fastingHours = fastingHours; }

    public int getEatingHours() { return eatingHours; }
    public void setEatingHours(int eatingHours) { this.eatingHours = eatingHours; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Long getStartedAtEpochMs() { return startedAtEpochMs; }
    public void setStartedAtEpochMs(Long startedAtEpochMs) { this.startedAtEpochMs = startedAtEpochMs; }
}
