package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

/**
 * JPA-сущность записи трекера воды (таблица {@code water_logs}).
 */
@Entity
@Table(name = "water_logs", indexes = {
    @Index(name = "idx_water_user_date", columnList = "user_id, date_iso")
})
public class WaterLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "date_iso", nullable = false, length = 10)
    private String dateIso;

    @Column(name = "amount_ml", nullable = false)
    private int amountMl;

    @Column(name = "time_hh_mm", nullable = false, length = 5)
    private String timeHhMm;

    public WaterLogEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getDateIso() { return dateIso; }
    public void setDateIso(String dateIso) { this.dateIso = dateIso; }

    public int getAmountMl() { return amountMl; }
    public void setAmountMl(int amountMl) { this.amountMl = amountMl; }

    public String getTimeHhMm() { return timeHhMm; }
    public void setTimeHhMm(String timeHhMm) { this.timeHhMm = timeHhMm; }
}
