package ru.zonin.caloriecalc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.util.Map;

/**
 * DTO личного кабинета, расчёта ИМТ, суточных норм и управления пользователями.
 */
public final class ProfileDtos {

    private ProfileDtos() {}

    @Schema(description = "Профиль пользователя и его целевые нормы ККБЖУ")
    public record UserProfileDto(
        @Schema(description = "Идентификатор пользователя", example = "1")
        Long id,
        @Schema(description = "Электронная почта", example = "m.zonin@mail.ru")
        String email,
        @Schema(description = "Полное имя", example = "Михаил Зонин")
        String fullName,
        @Schema(description = "Роль доступа (USER или ADMIN)", example = "USER")
        String role,
        @Schema(description = "Пол (MALE или FEMALE)", example = "MALE")
        String gender,
        @Schema(description = "Дата рождения в формате ISO yyyy-MM-dd", example = "2003-02-05")
        String birthDateIso,
        @Schema(description = "Рост в см", example = "181")
        int heightCm,
        @Schema(description = "Текущий вес в кг", example = "78.5")
        double weightKg,
        @Schema(description = "Целевой вес в кг", example = "75.0")
        double targetWeightKg,
        @Schema(description = "Цель (LOSE_WEIGHT, MAINTAIN, GAIN_MUSCLE)", example = "MAINTAIN")
        String goal,
        @Schema(description = "Уровень физической активности", example = "MODERATE")
        String activityLevel,
        @Schema(description = "Целевая суточная калорийность (ккал)", example = "2650")
        int dailyCaloriesTarget,
        @Schema(description = "Норма белков (г)", example = "179")
        int proteinTargetG,
        @Schema(description = "Норма жиров (г)", example = "82")
        int fatTargetG,
        @Schema(description = "Норма углеводов (г)", example = "298")
        int carbsTargetG,
        @Schema(description = "Норма воды (мл)", example = "2350")
        int waterTargetMl,
        @Schema(description = "Активна ли учётная запись", example = "true")
        boolean isActive
    ) {}

    @Schema(description = "Запрос на обновление антропометрии и целей профиля")
    public record UpdateProfileRequest(
        @Schema(description = "Полное имя", example = "Михаил Зонин")
        @NotBlank(message = "Имя обязательно")
        @Size(min = 2, max = 120, message = "Имя должно быть от 2 до 120 символов")
        String fullName,

        @Schema(description = "Пол (MALE / FEMALE)", example = "MALE")
        @NotBlank(message = "Пол обязателен")
        String gender,

        @Schema(description = "Дата рождения (yyyy-MM-dd)", example = "2003-02-05")
        @NotBlank(message = "Дата рождения обязательна")
        @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "Формат даты: yyyy-MM-dd")
        String birthDateIso,

        @Schema(description = "Рост (100–250 см)", example = "181")
        @Min(value = 100, message = "Рост не может быть меньше 100 см")
        @Max(value = 250, message = "Рост не может превышать 250 см")
        int heightCm,

        @Schema(description = "Текущий вес (30–300 кг)", example = "78.5")
        @DecimalMin(value = "30.0", message = "Вес должен быть не менее 30 кг")
        @DecimalMax(value = "300.0", message = "Вес должен быть не более 300 кг")
        double weightKg,

        @Schema(description = "Целевой вес (30–300 кг)", example = "75.0")
        @DecimalMin(value = "30.0", message = "Целевой вес должен быть не менее 30 кг")
        @DecimalMax(value = "300.0", message = "Целевой вес должен быть не более 300 кг")
        double targetWeightKg,

        @Schema(description = "Цель (LOSE_WEIGHT, MAINTAIN, GAIN_MUSCLE)", example = "MAINTAIN")
        @NotBlank(message = "Цель обязательна")
        String goal,

        @Schema(description = "Уровень активности (SEDENTARY, LIGHT, MODERATE, ACTIVE, VERY_ACTIVE)", example = "MODERATE")
        @NotBlank(message = "Уровень активности обязателен")
        String activityLevel,

        @Schema(description = "Пересчитать ККБЖУ автоматически по формуле Миффлина — Сан Жеора", example = "true")
        boolean recalculateTargets
    ) {}

    @Schema(description = "Запрос на ручную корректировку суточных норм КБЖУ")
    public record MacroTargetsUpdateRequest(
        @Schema(description = "Калорийность (1000–6000 ккал)", example = "2200")
        @Min(value = 1000, message = "Минимум 1000 ккал")
        @Max(value = 6000, message = "Максимум 6000 ккал")
        int dailyCaloriesTarget,

        @Schema(description = "Процент белков (%)", example = "30")
        @Min(5) @Max(80)
        int proteinPct,

        @Schema(description = "Процент жиров (%)", example = "30")
        @Min(5) @Max(80)
        int fatPct,

        @Schema(description = "Процент углеводов (%)", example = "40")
        @Min(5) @Max(80)
        int carbsPct,

        @Schema(description = "Норма воды (1000–5000 мл)", example = "2200")
        @Min(1000) @Max(5000)
        int waterTargetMl
    ) {}

    @Schema(description = "Распределение калорий по приёмам пищи в процентах (сумма = 100)")
    public record MealDistributionRequest(
        @Schema(description = "Карта: тип приёма пищи -> процент (BREAKFAST, LUNCH, DINNER, SNACK)")
        @NotEmpty(message = "Укажите распределение")
        Map<String, Integer> distribution
    ) {}

    @Schema(description = "Результат расчёта индекса массы тела (ИМТ)")
    public record BmiResultDto(
        @Schema(description = "Значение ИМТ", example = "24.0")
        double bmi,
        @Schema(description = "Категория по классификации ВОЗ", example = "Нормальная масса тела")
        String categoryTitle,
        @Schema(description = "Рекомендация", example = "Отличный показатель! Поддерживайте сбалансированный рацион")
        String advice,
        @Schema(description = "Нижняя граница нормального веса (кг)", example = "60.6")
        double minIdealWeightKg,
        @Schema(description = "Верхняя граница нормального веса (кг)", example = "81.6")
        double maxIdealWeightKg
    ) {}

    @Schema(description = "Запрос администратора на изменение роли и статуса пользователя")
    public record AdminUserUpdateRequest(
        @Schema(description = "Новая роль (USER или ADMIN)", example = "USER")
        @NotBlank(message = "Роль обязательна")
        String role,
        @Schema(description = "Активен ли пользователь", example = "true")
        boolean isActive
    ) {}
}
