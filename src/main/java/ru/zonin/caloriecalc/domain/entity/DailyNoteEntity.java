package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

/**
 * JPA-сущность заметки и самочувствия за конкретный день (таблица {@code daily_notes}).
 */
@Entity
@Table(
    name = "daily_notes",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_daily_note_user_date", columnNames = {"user_id", "date_iso"})
    }
)
public class DailyNoteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "date_iso", nullable = false, length = 10)
    private String dateIso;

    @Column(name = "sleep_hours")
    private Double sleepHours;

    @Column(name = "energy_level")
    private Integer energyLevel;

    @Column(length = 30)
    private String mood;

    @Column(name = "note_text", nullable = false, length = 1000)
    private String noteText = "";

    public DailyNoteEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getDateIso() { return dateIso; }
    public void setDateIso(String dateIso) { this.dateIso = dateIso; }

    public Double getSleepHours() { return sleepHours; }
    public void setSleepHours(Double sleepHours) { this.sleepHours = sleepHours; }

    public Integer getEnergyLevel() { return energyLevel; }
    public void setEnergyLevel(Integer energyLevel) { this.energyLevel = energyLevel; }

    public String getMood() { return mood; }
    public void setMood(String mood) { this.mood = mood; }

    public String getNoteText() { return noteText; }
    public void setNoteText(String noteText) { this.noteText = noteText != null ? noteText : ""; }
}
