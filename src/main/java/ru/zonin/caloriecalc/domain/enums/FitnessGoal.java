package ru.zonin.caloriecalc.domain.enums;

public enum FitnessGoal {
    LOSE_WEIGHT(0.85, "Похудеть"),
    MAINTAIN(1.00, "Поддерживать форму"),
    GAIN_MUSCLE(1.15, "Набрать мышечную массу");

    private final double calorieMultiplier;
    private final String displayName;

    FitnessGoal(double calorieMultiplier, String displayName) {
        this.calorieMultiplier = calorieMultiplier;
        this.displayName = displayName;
    }

    public double getCalorieMultiplier() {
        return calorieMultiplier;
    }

    public String getDisplayName() {
        return displayName;
    }
}
