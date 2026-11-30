package ru.zonin.caloriecalc.service;

import org.junit.jupiter.api.Test;
import ru.zonin.caloriecalc.domain.enums.ActivityLevel;
import ru.zonin.caloriecalc.domain.enums.FitnessGoal;
import ru.zonin.caloriecalc.domain.enums.Gender;
import ru.zonin.caloriecalc.exception.BusinessValidationException;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Модульные тесты бизнес-логики расчёта ККБЖУ, ИМТ и валидации дат.
 */
class NutritionCalculationServiceTest {

    private final NutritionCalculationService service = new NutritionCalculationService();

    @Test
    void calculateDailyTargetsRespectsGoalAdjustmentsAndMinimumCalories() {
        var lose = service.calculateDailyTargets(Gender.MALE, 23, 181, 78.5, ActivityLevel.MODERATE, FitnessGoal.LOSE_WEIGHT);
        var maintain = service.calculateDailyTargets(Gender.MALE, 23, 181, 78.5, ActivityLevel.MODERATE, FitnessGoal.MAINTAIN);
        var gain = service.calculateDailyTargets(Gender.MALE, 23, 181, 78.5, ActivityLevel.MODERATE, FitnessGoal.GAIN_MUSCLE);

        assertTrue(lose.caloriesTarget() < maintain.caloriesTarget());
        assertTrue(maintain.caloriesTarget() < gain.caloriesTarget());
        assertEquals(2350, maintain.waterTargetMl());

        var lowFemale = service.calculateDailyTargets(Gender.FEMALE, 50, 150, 40.0, ActivityLevel.SEDENTARY, FitnessGoal.LOSE_WEIGHT);
        assertTrue(lowFemale.caloriesTarget() >= 1200);
    }

    @Test
    void calculateMacrosFromPercentRejectsSumNotEqualTo100() {
        var valid = service.calculateMacrosFromPercent(2000, 30, 30, 40);
        assertEquals(150, valid.proteinG());

        assertThrows(
            BusinessValidationException.class,
            () -> service.calculateMacrosFromPercent(2000, 30, 30, 30)
        );
    }

    @Test
    void calculateBmiClassifiesNormalAndOverweight() {
        var normal = service.calculateBmi(72.0, 181);
        assertEquals("Нормальная масса тела", normal.categoryTitle());
        assertTrue(normal.minIdealWeightKg() < normal.maxIdealWeightKg());

        var over = service.calculateBmi(92.0, 175);
        assertEquals("Ожирение I степени", over.categoryTitle());
    }

    @Test
    void calculateRecipeTotalsAggregatesIngredientsAndRejectsEmpty() {
        var totals = service.calculateRecipeTotals(List.of(
            new NutritionCalculationService.IngredientInput(113.0, 23.6, 1.9, 0.4, 200.0),
            new NutritionCalculationService.IngredientInput(116.0, 2.8, 0.4, 24.6, 150.0)
        ));
        assertEquals(350.0, totals.weightGrams(), 0.1);
        assertEquals(400.0, totals.calories(), 0.1);
        assertEquals(51.4, totals.protein(), 0.1);

        assertThrows(BusinessValidationException.class, () -> service.calculateRecipeTotals(List.of()));
    }

    @Test
    void calculateAgeYearsEnforcesPhysiologicalAgeRange() {
        assertEquals(23, service.calculateAgeYears("2003-02-05", LocalDate.of(2026, 11, 29)));
        assertThrows(
            BusinessValidationException.class,
            () -> service.calculateAgeYears("2022-01-01", LocalDate.of(2026, 11, 29))
        );
    }

    @Test
    void calculateActivityScoreAndGoalForecastProduceExpectedValues() {
        double burned = service.calculateActivityCalories(
            ru.zonin.caloriecalc.domain.enums.ActivityType.RUNNING, 30, 80.0
        );
        assertEquals(340.0, burned, 0.5);

        var score = service.computeDailyNutritionScore(
            2000, 2000, 0,
            140, 140, 65, 65, 220, 220,
            30.0, 2000, 2000, true
        );
        assertEquals(100, score.score());
        assertEquals("Отлично", score.label());

        var forecast = service.computeGoalForecast(
            80.0, 75.0, 2400, List.of(1700.0, 1800.0, 1750.0), LocalDate.of(2026, 11, 30)
        );
        assertNotNull(forecast.daysToGoal());
        assertTrue(forecast.daysToGoal() > 0);
        assertNotNull(forecast.forecastDateIso());
    }
}
