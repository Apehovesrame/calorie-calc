package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

/**
 * JPA-сущность замеров тела и динамики веса (таблица {@code body_measurements}).
 */
@Entity
@Table(name = "body_measurements", indexes = {
    @Index(name = "idx_measure_user_date", columnList = "user_id, date_iso")
})
public class BodyMeasurementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "date_iso", nullable = false, length = 10)
    private String dateIso;

    @Column(name = "weight_kg", nullable = false)
    private double weightKg;

    @Column(name = "shoulders_cm")
    private Double shouldersCm;

    @Column(name = "chest_cm")
    private Double chestCm;

    @Column(name = "arms_cm")
    private Double armsCm;

    @Column(name = "waist_cm")
    private Double waistCm;

    @Column(name = "abdomen_cm")
    private Double abdomenCm;

    @Column(name = "hips_cm")
    private Double hipsCm;

    @Column(name = "thigh_cm")
    private Double thighCm;

    public BodyMeasurementEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getDateIso() { return dateIso; }
    public void setDateIso(String dateIso) { this.dateIso = dateIso; }

    public double getWeightKg() { return weightKg; }
    public void setWeightKg(double weightKg) { this.weightKg = weightKg; }

    public Double getShouldersCm() { return shouldersCm; }
    public void setShouldersCm(Double shouldersCm) { this.shouldersCm = shouldersCm; }

    public Double getChestCm() { return chestCm; }
    public void setChestCm(Double chestCm) { this.chestCm = chestCm; }

    public Double getArmsCm() { return armsCm; }
    public void setArmsCm(Double armsCm) { this.armsCm = armsCm; }

    public Double getWaistCm() { return waistCm; }
    public void setWaistCm(Double waistCm) { this.waistCm = waistCm; }

    public Double getAbdomenCm() { return abdomenCm; }
    public void setAbdomenCm(Double abdomenCm) { this.abdomenCm = abdomenCm; }

    public Double getHipsCm() { return hipsCm; }
    public void setHipsCm(Double hipsCm) { this.hipsCm = hipsCm; }

    public Double getThighCm() { return thighCm; }
    public void setThighCm(Double thighCm) { this.thighCm = thighCm; }

    /**
     * Заполняет незаданные обхваты последними сохранёнными значениями из истории,
     * чтобы фиксация только нового веса не обнуляла ранее введённые замеры тела.
     */
    public void fillMissingCircumferencesFrom(java.util.List<BodyMeasurementEntity> history) {
        if (history == null) return;
        for (BodyMeasurementEntity prev : history) {
            if (this.shouldersCm == null) this.shouldersCm = prev.getShouldersCm();
            if (this.chestCm == null) this.chestCm = prev.getChestCm();
            if (this.armsCm == null) this.armsCm = prev.getArmsCm();
            if (this.waistCm == null) this.waistCm = prev.getWaistCm();
            if (this.abdomenCm == null) this.abdomenCm = prev.getAbdomenCm();
            if (this.hipsCm == null) this.hipsCm = prev.getHipsCm();
            if (this.thighCm == null) this.thighCm = prev.getThighCm();
        }
    }
}
