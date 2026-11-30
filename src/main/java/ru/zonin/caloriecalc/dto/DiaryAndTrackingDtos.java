package ru.zonin.caloriecalc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.List;

/**
 * DTO дневника питания, истории, трекера воды, замеров тела и e-mail уведомлений.
 */
public final class DiaryAndTrackingDtos {

    private DiaryAndTrackingDtos() {}

    @Schema(description = "Запись дневника питания")
    public record DiaryEntryDto(
        @Schema(description = "ID записи", example = "1")
        Long id,
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        String dateIso,
        @Schema(description = "Время (HH:mm)", example = "08:30")
        String timeHhMm,
        @Schema(description = "Приём пищи (BREAKFAST, LUNCH, DINNER, SNACK)", example = "BREAKFAST")
        String mealType,
        @Schema(description = "Тип позиции (PRODUCT или RECIPE)", example = "RECIPE")
        String itemType,
        @Schema(description = "ID продукта (если itemType=PRODUCT)")
        Long productId,
        @Schema(description = "ID рецепта (если itemType=RECIPE)")
        Long recipeId,
        @Schema(description = "Наименование блюда или продукта", example = "Овсяная каша с бананом")
        String itemName,
        @Schema(description = "Масса порции (г)", example = "380.0")
        double weightGrams,
        @Schema(description = "Калорийность (ккал)", example = "413.4")
        double calories,
        @Schema(description = "Белки (г)", example = "13.9")
        double protein,
        @Schema(description = "Жиры (г)", example = "8.7")
        double fat,
        @Schema(description = "Углеводы (г)", example = "72.1")
        double carbs,
        @Schema(description = "Клетчатка (г)", example = "6.8")
        double fiber
    ) {}

    @Schema(description = "Запрос на добавление продукта, рецепта или быстрых калорий в дневник питания")
    public record CreateDiaryEntryRequest(
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        @NotBlank(message = "Дата обязательна")
        @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "Формат даты: yyyy-MM-dd")
        String dateIso,

        @Schema(description = "Время (HH:mm)", example = "13:15")
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Формат времени: HH:mm")
        String timeHhMm,

        @Schema(description = "Приём пищи (BREAKFAST, LUNCH, DINNER, SNACK)", example = "LUNCH")
        @NotBlank(message = "Тип приёма пищи обязателен")
        String mealType,

        @Schema(description = "Тип позиции (PRODUCT, RECIPE или QUICK)", example = "PRODUCT")
        @NotBlank(message = "Тип позиции обязателен")
        String itemType,

        @Schema(description = "ID продукта (обязательно для PRODUCT)", example = "6")
        Long productId,

        @Schema(description = "ID рецепта (обязательно для RECIPE)")
        Long recipeId,

        @Schema(description = "Масса порции в граммах (1–5000, необязательно для QUICK)", example = "180.0")
        @DecimalMin(value = "0.0", message = "Масса не может быть отрицательной")
        @DecimalMax(value = "5000.0", message = "Масса должна быть <= 5000 г")
        Double weightGrams,

        @Schema(description = "Название (для QUICK-записи быстрых калорий)", example = "Бизнес-ланч в кафе")
        @Size(max = 160)
        String itemName,

        @Schema(description = "Калорийность (обязательно для QUICK, 1–5000)", example = "550.0")
        @DecimalMin(value = "1.0") @DecimalMax(value = "5000.0")
        Double calories,

        @Schema(description = "Белки, г (опционально для QUICK)")
        @DecimalMin(value = "0.0") @DecimalMax(value = "500.0")
        Double protein,

        @Schema(description = "Жиры, г (опционально для QUICK)")
        @DecimalMin(value = "0.0") @DecimalMax(value = "500.0")
        Double fat,

        @Schema(description = "Углеводы, г (опционально для QUICK)")
        @DecimalMin(value = "0.0") @DecimalMax(value = "500.0")
        Double carbs,

        @Schema(description = "Клетчатка, г (опционально для QUICK)")
        @DecimalMin(value = "0.0") @DecimalMax(value = "200.0")
        Double fiber
    ) {}

    @Schema(description = "Запрос копирования рациона, приёма пищи или отдельной записи на выбранные даты и приём пищи")
    public record CopyDiaryRequest(
        @Schema(description = "Исходная дата (yyyy-MM-dd)", example = "2026-11-29")
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String sourceDateIso,

        @Schema(description = "Целевая дата (yyyy-MM-dd)", example = "2026-11-30")
        @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String targetDateIso,

        @Schema(description = "Фильтр исходного приёма пищи (BREAKFAST/LUNCH/DINNER/SNACK или null для копирования всего дня)")
        String mealType,

        @Schema(description = "Целевой приём пищи (опционально; если null — сохраняется исходный)")
        String targetMealType,

        @Schema(description = "Список целевых дат (yyyy-MM-dd) для копирования сразу на несколько дней")
        List<@Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") String> targetDateIsos,

        @Schema(description = "ID отдельной записи дневника (для копирования или переноса конкретной позиции)")
        Long entryId,

        @Schema(description = "Удалить исходную запись после копирования (режим «Перенести»)")
        Boolean deleteSource
    ) {
        public CopyDiaryRequest(String sourceDateIso, String targetDateIso, String mealType) {
            this(sourceDateIso, targetDateIso, mealType, null, null, null, null);
        }
    }

    @Schema(description = "Запрос изменения массы существующей записи дневника")
    public record UpdateDiaryWeightRequest(
        @Schema(description = "Новая масса в граммах", example = "220.0")
        @DecimalMin(value = "1.0") @DecimalMax(value = "5000.0")
        double weightGrams
    ) {}

    @Schema(description = "Агрегированная сводка питания за один день")
    public record DailySummaryDto(
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        String dateIso,
        @Schema(description = "Всего калорий (ккал)", example = "1840.5")
        double totalCalories,
        @Schema(description = "Всего белков (г)", example = "138.2")
        double totalProtein,
        @Schema(description = "Всего жиров (г)", example = "59.4")
        double totalFat,
        @Schema(description = "Всего углеводов (г)", example = "192.0")
        double totalCarbs,
        @Schema(description = "Всего клетчатки (г)", example = "24.5")
        double totalFiber,
        @Schema(description = "Сожжено активностью (ккал)", example = "320.0")
        double burnedCalories,
        @Schema(description = "Всего выпито воды (мл)", example = "1750")
        int totalWaterMl,
        @Schema(description = "Количество записей", example = "5")
        int entriesCount
    ) {
        public DailySummaryDto(
            String dateIso,
            double totalCalories,
            double totalProtein,
            double totalFat,
            double totalCarbs,
            int totalWaterMl,
            int entriesCount
        ) {
            this(dateIso, totalCalories, totalProtein, totalFat, totalCarbs, 0.0, 0.0, totalWaterMl, entriesCount);
        }
    }

    @Schema(description = "Стрик, прогноз цели и индекс качества дня (0–100)")
    public record DiaryInsightsDto(
        String dateIso,
        int streakDays,
        int score,
        String scoreLabel,
        int calorieScore,
        int macroScore,
        int waterScore,
        int fiberScore,
        double consumedCalories,
        double burnedCalories,
        double fiberGrams,
        int fiberTargetG,
        Integer forecastDaysToGoal,
        String forecastDateIso,
        String forecastSummary,
        double avgDailyCalories
    ) {}

    @Schema(description = "Запись физической активности / тренировки")
    public record ActivityLogDto(
        Long id,
        String dateIso,
        String timeHhMm,
        String activityType,
        String activityTypeName,
        String title,
        int durationMin,
        double caloriesBurned
    ) {}

    @Schema(description = "Запрос добавления физической активности")
    public record CreateActivityRequest(
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String dateIso,
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$")
        String timeHhMm,
        @NotBlank
        String activityType,
        @Size(max = 140)
        String title,
        @Min(1) @Max(600)
        int durationMin,
        @DecimalMin("1.0") @DecimalMax("5000.0")
        Double caloriesOverride
    ) {}

    @Schema(description = "Заметка и самочувствие за день")
    public record DailyNoteDto(
        Long id,
        String dateIso,
        Double sleepHours,
        Integer energyLevel,
        String mood,
        String noteText
    ) {}

    @Schema(description = "Запрос сохранения заметки и самочувствия за день")
    public record UpsertDailyNoteRequest(
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String dateIso,
        @DecimalMin("0.0") @DecimalMax("24.0")
        Double sleepHours,
        @Min(1) @Max(5)
        Integer energyLevel,
        @Size(max = 30)
        String mood,
        @Size(max = 1000)
        String noteText
    ) {}

    @Schema(description = "Состояние таймера интервального голодания")
    public record FastingStateDto(
        String protocol,
        int fastingHours,
        int eatingHours,
        boolean active,
        Long startedAtEpochMs
    ) {}

    @Schema(description = "Обновление таймера интервального голодания")
    public record UpdateFastingStateRequest(
        @NotBlank @Size(max = 16)
        String protocol,
        @Min(1) @Max(23)
        int fastingHours,
        @Min(1) @Max(23)
        int eatingHours,
        boolean active,
        Long startedAtEpochMs
    ) {}

    @Schema(description = "Запись трекера воды")
    public record WaterLogDto(
        Long id,
        String dateIso,
        int amountMl,
        String timeHhMm
    ) {}

    @Schema(description = "Запрос добавления воды")
    public record AddWaterRequest(
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String dateIso,
        @Schema(description = "Объём воды (50–3000 мл)", example = "250")
        @Min(50) @Max(3000)
        int amountMl
    ) {}

    @Schema(description = "Запрос установки точного суточного объёма воды")
    public record SetWaterRequest(
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String dateIso,
        @Schema(description = "Итоговый объём воды за дату (0–5000 мл)", example = "1250")
        @Min(0) @Max(5000)
        int amountMl
    ) {}

    @Schema(description = "Замер тела и веса")
    public record BodyMeasurementDto(
        Long id,
        String dateIso,
        double weightKg,
        Double shouldersCm,
        Double chestCm,
        Double armsCm,
        Double waistCm,
        Double abdomenCm,
        Double hipsCm,
        Double thighCm
    ) {}

    @Schema(description = "Запрос сохранения замера тела")
    public record AddMeasurementRequest(
        @Schema(description = "Дата (yyyy-MM-dd)", example = "2026-11-29")
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$")
        String dateIso,
        @Schema(description = "Вес (30–300 кг)", example = "78.2")
        @DecimalMin("30.0") @DecimalMax("300.0")
        double weightKg,
        Double shouldersCm,
        Double chestCm,
        Double armsCm,
        Double waistCm,
        Double abdomenCm,
        Double hipsCm,
        Double thighCm
    ) {}

    @Schema(description = "Статус отправки e-mail уведомления")
    public record NotificationStatusDto(
        @Schema(description = "Получатель письма")
        String recipientEmail,
        @Schema(description = "Тема письма")
        String subject,
        @Schema(description = "Отправлено через SMTP или сохранено в журнал (если SMTP отключён)")
        String deliveryMode,
        @Schema(description = "Пояснение результата")
        String message
    ) {}

    @Schema(description = "Настройки персональных напоминаний пользователя")
    public record NotificationPreferencesDto(
        boolean breakfastEnabled,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String breakfastTime,
        boolean snackEnabled,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String snackTime,
        boolean lunchEnabled,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String lunchTime,
        boolean dinnerEnabled,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String dinnerTime,
        boolean waterEnabled,
        @NotEmpty @Size(min = 1, max = 12) List<@Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String> waterTimes,
        boolean activityEnabled,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String activityTime,
        boolean weighInEnabled,
        @Min(1) @Max(7) int weighInDayOfWeek,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String weighInTime,
        boolean emailDigestEnabled
    ) {
        public static NotificationPreferencesDto defaults(boolean emailDigestEnabled) {
            return new NotificationPreferencesDto(
                true, "08:00",
                false, "10:00",
                true, "12:00",
                true, "18:00",
                true, List.of("12:00"),
                false, "19:00",
                true, 1, "07:30",
                emailDigestEnabled
            );
        }
    }
}
