package ru.zonin.caloriecalc.service;

import org.springframework.stereotype.Service;
import ru.zonin.caloriecalc.domain.enums.ActivityLevel;
import ru.zonin.caloriecalc.domain.enums.FitnessGoal;
import ru.zonin.caloriecalc.domain.enums.Gender;
import ru.zonin.caloriecalc.dto.ProfileDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;

/**
 * Сервис расчёта ККБЖУ по формуле Миффлина — Сан Жеора, расчёта ИМТ и пищевой ценности блюд.
 */
@Service
public class NutritionCalculationService {

    public record DailyTargets(
        int caloriesTarget,
        int proteinTargetG,
        int fatTargetG,
        int carbsTargetG,
        int waterTargetMl,
        int bmr,
        int tdee
    ) {}

    public record MacroGrams(int proteinG, int fatG, int carbsG) {}

    public record NutritionTotals(
        double weightGrams,
        double calories,
        double protein,
        double fat,
        double carbs
    ) {}

    public record IngredientInput(
        double caloriesPer100g,
        double proteinPer100g,
        double fatPer100g,
        double carbsPer100g,
        double weightGrams
    ) {}

    public int calculateAgeYears(String birthDateIso, LocalDate referenceDate) {
        LocalDate birthDate;
        try {
            birthDate = LocalDate.parse(birthDateIso);
        } catch (Exception ex) {
            throw new BusinessValidationException("Некорректная дата рождения: " + birthDateIso);
        }
        int age = Period.between(birthDate, referenceDate).getYears();
        if (age < 12 || age > 110) {
            throw new BusinessValidationException("Возраст пользователя должен быть от 12 до 110 лет");
        }
        return age;
    }

    public DailyTargets calculateDailyTargets(
        Gender gender,
        int ageYears,
        int heightCm,
        double weightKg,
        ActivityLevel activityLevel,
        FitnessGoal goal
    ) {
        double genderOffset = (gender == Gender.MALE) ? 5.0 : -161.0;
        int bmr = (int) Math.round(10.0 * weightKg + 6.25 * heightCm - 5.0 * ageYears + genderOffset);
        int tdee = (int) Math.round(bmr * activityLevel.getFactor());

        int minSafeCalories = (gender == Gender.MALE) ? 1400 : 1200;
        int targetCalories = Math.max(minSafeCalories, (int) Math.round(tdee * goal.getCalorieMultiplier()));

        int pPct;
        int fPct;
        int cPct;
        switch (goal) {
            case LOSE_WEIGHT -> { pPct = 30; fPct = 30; cPct = 40; }
            case MAINTAIN -> { pPct = 27; fPct = 28; cPct = 45; }
            case GAIN_MUSCLE -> { pPct = 28; fPct = 25; cPct = 47; }
            default -> { pPct = 27; fPct = 28; cPct = 45; }
        }

        MacroGrams macros = calculateMacrosFromPercent(targetCalories, pPct, fPct, cPct);
        int waterTargetMl = Math.min(4000, Math.max(1500, (int) (Math.round((weightKg * 30.0) / 50.0) * 50)));

        return new DailyTargets(
            targetCalories,
            macros.proteinG(),
            macros.fatG(),
            macros.carbsG(),
            waterTargetMl,
            bmr,
            tdee
        );
    }

    public MacroGrams calculateMacrosFromPercent(int calories, int proteinPct, int fatPct, int carbsPct) {
        if (proteinPct + fatPct + carbsPct != 100) {
            throw new BusinessValidationException(
                "Сумма процентов Б/Ж/У должна составлять 100% (передано " + (proteinPct + fatPct + carbsPct) + "%)"
            );
        }
        int proteinG = (int) Math.round((calories * (proteinPct / 100.0)) / 4.0);
        int fatG = (int) Math.round((calories * (fatPct / 100.0)) / 9.0);
        int carbsG = (int) Math.round((calories * (carbsPct / 100.0)) / 4.0);
        return new MacroGrams(proteinG, fatG, carbsG);
    }

    public ProfileDtos.BmiResultDto calculateBmi(double weightKg, int heightCm) {
        double heightM = heightCm / 100.0;
        double heightSq = heightM * heightM;
        double rawBmi = weightKg / heightSq;
        double roundedBmi = round1(rawBmi);

        String title;
        String advice;
        if (rawBmi < 16.0) {
            title = "Выраженный дефицит массы";
            advice = "Рекомендуется профицит калорий и консультация специалиста";
        } else if (rawBmi < 18.5) {
            title = "Недостаточная масса тела";
            advice = "Полезен мягкий профицит калорий и силовые тренировки";
        } else if (rawBmi < 25.0) {
            title = "Нормальная масса тела";
            advice = "Отличный показатель! Поддерживайте сбалансированный рацион";
        } else if (rawBmi < 30.0) {
            title = "Избыточная масса тела";
            advice = "Рекомендуется умеренный дефицит калорий и больше активности";
        } else if (rawBmi < 35.0) {
            title = "Ожирение I степени";
            advice = "Плавный дефицит −15% и регулярный учёт КБЖУ помогут снизить вес";
        } else if (rawBmi < 40.0) {
            title = "Ожирение II степени";
            advice = "Сфокусируйтесь на дефиците калорий и постепенной активности";
        } else {
            title = "Ожирение III степени";
            advice = "Желательно наблюдение врача и мягкая коррекция рациона";
        }

        return new ProfileDtos.BmiResultDto(
            roundedBmi,
            title,
            advice,
            round1(18.5 * heightSq),
            round1(24.9 * heightSq)
        );
    }

    public NutritionTotals calculatePortion(
        double caloriesPer100g,
        double proteinPer100g,
        double fatPer100g,
        double carbsPer100g,
        double weightGrams
    ) {
        double factor = weightGrams / 100.0;
        return new NutritionTotals(
            round1(weightGrams),
            round1(caloriesPer100g * factor),
            round1(proteinPer100g * factor),
            round1(fatPer100g * factor),
            round1(carbsPer100g * factor)
        );
    }

    public NutritionTotals calculateRecipeTotals(List<IngredientInput> ingredients) {
        if (ingredients == null || ingredients.isEmpty()) {
            throw new BusinessValidationException("Рецепт должен содержать хотя бы один ингредиент");
        }
        double totalW = 0.0;
        double totalCal = 0.0;
        double totalProt = 0.0;
        double totalFat = 0.0;
        double totalCarbs = 0.0;

        for (IngredientInput item : ingredients) {
            double factor = item.weightGrams() / 100.0;
            totalW += item.weightGrams();
            totalCal += item.caloriesPer100g() * factor;
            totalProt += item.proteinPer100g() * factor;
            totalFat += item.fatPer100g() * factor;
            totalCarbs += item.carbsPer100g() * factor;
        }
        return new NutritionTotals(
            round1(totalW),
            round1(totalCal),
            round1(totalProt),
            round1(totalFat),
            round1(totalCarbs)
        );
    }

    public double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
