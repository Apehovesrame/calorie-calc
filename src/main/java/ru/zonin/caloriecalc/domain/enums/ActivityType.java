package ru.zonin.caloriecalc.domain.enums;

/**
 * Типы физической активности с метаболическим эквивалентом (MET) для оценки расхода калорий.
 */
public enum ActivityType {
    WALKING("Ходьба", 3.8),
    RUNNING("Бег", 8.5),
    CYCLING("Велосипед", 6.8),
    SWIMMING("Плавание", 7.0),
    GYM("Силовая / Зал", 5.5),
    CARDIO("Кардио / HIIT", 9.0),
    YOGA("Йога / Растяжка", 3.0),
    OTHER("Другая тренировка", 5.0);

    private final String displayName;
    private final double met;

    ActivityType(String displayName, double met) {
        this.displayName = displayName;
        this.met = met;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getMet() {
        return met;
    }
}
