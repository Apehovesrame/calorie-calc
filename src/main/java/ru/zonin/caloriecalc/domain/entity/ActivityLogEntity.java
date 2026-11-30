package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;
import ru.zonin.caloriecalc.domain.enums.ActivityType;

/**
 * JPA-сущность записи физической активности / тренировки (таблица {@code activity_logs}).
 */
@Entity
@Table(name = "activity_logs", indexes = {
    @Index(name = "idx_activity_user_date", columnList = "user_id, date_iso")
})
public class ActivityLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "date_iso", nullable = false, length = 10)
    private String dateIso;

    @Column(name = "time_hh_mm", nullable = false, length = 5)
    private String timeHhMm;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 30)
    private ActivityType activityType = ActivityType.WALKING;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(name = "duration_min", nullable = false)
    private int durationMin;

    @Column(name = "calories_burned", nullable = false)
    private double caloriesBurned;

    public ActivityLogEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getDateIso() { return dateIso; }
    public void setDateIso(String dateIso) { this.dateIso = dateIso; }

    public String getTimeHhMm() { return timeHhMm; }
    public void setTimeHhMm(String timeHhMm) { this.timeHhMm = timeHhMm; }

    public ActivityType getActivityType() { return activityType; }
    public void setActivityType(ActivityType activityType) { this.activityType = activityType; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public int getDurationMin() { return durationMin; }
    public void setDurationMin(int durationMin) { this.durationMin = durationMin; }

    public double getCaloriesBurned() { return caloriesBurned; }
    public void setCaloriesBurned(double caloriesBurned) { this.caloriesBurned = caloriesBurned; }
}
