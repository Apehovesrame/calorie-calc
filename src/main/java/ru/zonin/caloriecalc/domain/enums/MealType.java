package ru.zonin.caloriecalc.domain.enums;

public enum MealType {
    BREAKFAST("Завтрак", 30),
    LUNCH("Обед", 40),
    DINNER("Ужин", 20),
    SNACK("Перекус", 10);

    private final String displayName;
    private final int defaultPercent;

    MealType(String displayName, int defaultPercent) {
        this.displayName = displayName;
        this.defaultPercent = defaultPercent;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getDefaultPercent() {
        return defaultPercent;
    }
}
