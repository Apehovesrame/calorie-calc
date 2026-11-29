package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;
import ru.zonin.caloriecalc.domain.enums.ActivityLevel;
import ru.zonin.caloriecalc.domain.enums.FitnessGoal;
import ru.zonin.caloriecalc.domain.enums.Gender;
import ru.zonin.caloriecalc.domain.enums.UserRole;

import java.time.LocalDate;

/**
 * JPA-сущность пользователя системы (таблица {@code users} в PostgreSQL).
 */
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_users_email", columnList = "email", unique = true)
})
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role = UserRole.USER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Gender gender = Gender.MALE;

    @Column(name = "birth_date_iso", nullable = false, length = 10)
    private String birthDateIso = "2003-02-05";

    @Column(name = "height_cm", nullable = false)
    private int heightCm = 180;

    @Column(name = "weight_kg", nullable = false)
    private double weightKg = 75.0;

    @Column(name = "target_weight_kg", nullable = false)
    private double targetWeightKg = 72.0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FitnessGoal goal = FitnessGoal.MAINTAIN;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_level", nullable = false, length = 30)
    private ActivityLevel activityLevel = ActivityLevel.MODERATE;

    @Column(name = "daily_calories_target", nullable = false)
    private int dailyCaloriesTarget = 2200;

    @Column(name = "protein_target_g", nullable = false)
    private int proteinTargetG = 148;

    @Column(name = "fat_target_g", nullable = false)
    private int fatTargetG = 68;

    @Column(name = "carbs_target_g", nullable = false)
    private int carbsTargetG = 248;

    @Column(name = "water_target_ml", nullable = false)
    private int waterTargetMl = 2250;

    @Column(name = "meal_distribution_spec", nullable = false, length = 150)
    private String mealDistributionSpec = "BREAKFAST:30,LUNCH:40,DINNER:20,SNACK:10";

    @Column(name = "onboarding_completed", nullable = false)
    private boolean onboardingCompleted = false;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "email_digest_enabled", nullable = false)
    private boolean emailDigestEnabled = true;

    @Column(name = "notification_prefs_spec", length = 1000)
    private String notificationPrefsSpec;

    @Column(name = "created_at_iso", nullable = false, length = 10)
    private String createdAtIso = LocalDate.now().toString();

    public UserEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public UserRole getRole() { return role; }
    public void setRole(UserRole role) { this.role = role; }

    public Gender getGender() { return gender; }
    public void setGender(Gender gender) { this.gender = gender; }

    public String getBirthDateIso() { return birthDateIso; }
    public void setBirthDateIso(String birthDateIso) { this.birthDateIso = birthDateIso; }

    public int getHeightCm() { return heightCm; }
    public void setHeightCm(int heightCm) { this.heightCm = heightCm; }

    public double getWeightKg() { return weightKg; }
    public void setWeightKg(double weightKg) { this.weightKg = weightKg; }

    public double getTargetWeightKg() { return targetWeightKg; }
    public void setTargetWeightKg(double targetWeightKg) { this.targetWeightKg = targetWeightKg; }

    public FitnessGoal getGoal() { return goal; }
    public void setGoal(FitnessGoal goal) { this.goal = goal; }

    public ActivityLevel getActivityLevel() { return activityLevel; }
    public void setActivityLevel(ActivityLevel activityLevel) { this.activityLevel = activityLevel; }

    public int getDailyCaloriesTarget() { return dailyCaloriesTarget; }
    public void setDailyCaloriesTarget(int dailyCaloriesTarget) { this.dailyCaloriesTarget = dailyCaloriesTarget; }

    public int getProteinTargetG() { return proteinTargetG; }
    public void setProteinTargetG(int proteinTargetG) { this.proteinTargetG = proteinTargetG; }

    public int getFatTargetG() { return fatTargetG; }
    public void setFatTargetG(int fatTargetG) { this.fatTargetG = fatTargetG; }

    public int getCarbsTargetG() { return carbsTargetG; }
    public void setCarbsTargetG(int carbsTargetG) { this.carbsTargetG = carbsTargetG; }

    public int getWaterTargetMl() { return waterTargetMl; }
    public void setWaterTargetMl(int waterTargetMl) { this.waterTargetMl = waterTargetMl; }

    public String getMealDistributionSpec() { return mealDistributionSpec; }
    public void setMealDistributionSpec(String mealDistributionSpec) { this.mealDistributionSpec = mealDistributionSpec; }

    public boolean isOnboardingCompleted() { return onboardingCompleted; }
    public void setOnboardingCompleted(boolean onboardingCompleted) { this.onboardingCompleted = onboardingCompleted; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isEmailDigestEnabled() { return emailDigestEnabled; }
    public void setEmailDigestEnabled(boolean emailDigestEnabled) { this.emailDigestEnabled = emailDigestEnabled; }

    public String getNotificationPrefsSpec() { return notificationPrefsSpec; }
    public void setNotificationPrefsSpec(String notificationPrefsSpec) { this.notificationPrefsSpec = notificationPrefsSpec; }

    public String getCreatedAtIso() { return createdAtIso; }
    public void setCreatedAtIso(String createdAtIso) { this.createdAtIso = createdAtIso; }
}
