package ru.zonin.caloriecalc.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.zonin.caloriecalc.domain.entity.ActivityLogEntity;
import ru.zonin.caloriecalc.domain.entity.BodyMeasurementEntity;
import ru.zonin.caloriecalc.domain.entity.DailyNoteEntity;
import ru.zonin.caloriecalc.domain.entity.DiaryEntryEntity;
import ru.zonin.caloriecalc.domain.entity.FastingSessionEntity;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.entity.WaterLogEntity;
import ru.zonin.caloriecalc.domain.enums.ActivityType;
import ru.zonin.caloriecalc.domain.enums.DiaryItemType;
import ru.zonin.caloriecalc.domain.enums.MealType;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.exception.ForbiddenOperationException;
import ru.zonin.caloriecalc.exception.ResourceNotFoundException;
import ru.zonin.caloriecalc.repository.ActivityLogRepository;
import ru.zonin.caloriecalc.repository.BodyMeasurementRepository;
import ru.zonin.caloriecalc.repository.DailyNoteRepository;
import ru.zonin.caloriecalc.repository.DiaryEntryRepository;
import ru.zonin.caloriecalc.repository.FastingSessionRepository;
import ru.zonin.caloriecalc.repository.WaterLogRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Сервис ведения дневника питания, водного баланса и замеров тела.
 */
@Service
public class DiaryAndTrackingService {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final DiaryEntryRepository diaryRepository;
    private final WaterLogRepository waterRepository;
    private final BodyMeasurementRepository measurementRepository;
    private final ActivityLogRepository activityRepository;
    private final DailyNoteRepository noteRepository;
    private final FastingSessionRepository fastingRepository;
    private final AuthAndProfileService authAndProfileService;
    private final CatalogAndRecipeService catalogService;
    private final NutritionCalculationService nutritionService;

    public DiaryAndTrackingService(
        DiaryEntryRepository diaryRepository,
        WaterLogRepository waterRepository,
        BodyMeasurementRepository measurementRepository,
        ActivityLogRepository activityRepository,
        DailyNoteRepository noteRepository,
        FastingSessionRepository fastingRepository,
        AuthAndProfileService authAndProfileService,
        CatalogAndRecipeService catalogService,
        NutritionCalculationService nutritionService
    ) {
        this.diaryRepository = diaryRepository;
        this.waterRepository = waterRepository;
        this.measurementRepository = measurementRepository;
        this.activityRepository = activityRepository;
        this.noteRepository = noteRepository;
        this.fastingRepository = fastingRepository;
        this.authAndProfileService = authAndProfileService;
        this.catalogService = catalogService;
        this.nutritionService = nutritionService;
    }

    // --- Дневник питания ---

    @Transactional(readOnly = true)
    public List<DiaryAndTrackingDtos.DiaryEntryDto> getDiaryByDate(Long userId, String dateIso) {
        validateDate(dateIso);
        return diaryRepository.findAllByUserIdAndDateIsoOrderByMealTypeAscTimeHhMmAscIdAsc(userId, dateIso)
            .stream().map(this::toDiaryDto).toList();
    }

    @Transactional(readOnly = true)
    public List<DiaryAndTrackingDtos.DailySummaryDto> getDailySummaries(Long userId, String fromIso, String toIso) {
        LocalDate from = validateDate(fromIso);
        LocalDate to = validateDate(toIso);
        if (from.isAfter(to)) {
            throw new BusinessValidationException("Начальная дата не может быть позже конечной");
        }
        List<DiaryEntryEntity> entries = diaryRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(userId, fromIso, toIso);
        List<ActivityLogEntity> activities = activityRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescIdDesc(userId, fromIso, toIso);

        Map<String, List<DiaryEntryEntity>> grouped = new LinkedHashMap<>();
        for (DiaryEntryEntity e : entries) {
            grouped.computeIfAbsent(e.getDateIso(), k -> new ArrayList<>()).add(e);
        }
        Map<String, Double> burnedByDate = new HashMap<>();
        for (ActivityLogEntity a : activities) {
            burnedByDate.merge(a.getDateIso(), a.getCaloriesBurned(), Double::sum);
        }

        List<DiaryAndTrackingDtos.DailySummaryDto> result = new ArrayList<>();
        for (Map.Entry<String, List<DiaryEntryEntity>> entry : grouped.entrySet()) {
            String date = entry.getKey();
            List<DiaryEntryEntity> dayEntries = entry.getValue();
            double cal = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCalories).sum();
            double prot = dayEntries.stream().mapToDouble(DiaryEntryEntity::getProtein).sum();
            double fat = dayEntries.stream().mapToDouble(DiaryEntryEntity::getFat).sum();
            double carbs = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCarbs).sum();
            double fiber = dayEntries.stream().mapToDouble(DiaryEntryEntity::getFiber).sum();
            double burned = burnedByDate.getOrDefault(date, 0.0);
            int water = waterRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, date)
                .stream().mapToInt(WaterLogEntity::getAmountMl).sum();
            result.add(new DiaryAndTrackingDtos.DailySummaryDto(
                date,
                nutritionService.round1(cal),
                nutritionService.round1(prot),
                nutritionService.round1(fat),
                nutritionService.round1(carbs),
                nutritionService.round1(fiber),
                nutritionService.round1(burned),
                water,
                dayEntries.size()
            ));
        }
        result.sort(Comparator.comparing(DiaryAndTrackingDtos.DailySummaryDto::dateIso).reversed());
        return result;
    }

    @Transactional
    public DiaryAndTrackingDtos.DiaryEntryDto addDiaryEntry(
        Long userId,
        DiaryAndTrackingDtos.CreateDiaryEntryRequest req
    ) {
        validateDate(req.dateIso());
        UserEntity user = authAndProfileService.findUser(userId);
        MealType mealType = parseEnum(MealType.class, req.mealType(), "приём пищи");
        DiaryItemType itemType = parseEnum(DiaryItemType.class, req.itemType(), "тип позиции");

        DiaryEntryEntity entry = new DiaryEntryEntity();
        entry.setUser(user);
        entry.setDateIso(req.dateIso().trim());
        entry.setTimeHhMm(
            (req.timeHhMm() != null && !req.timeHhMm().isBlank())
                ? req.timeHhMm().trim()
                : LocalTime.now().format(TIME_FORMATTER)
        );
        entry.setMealType(mealType);
        entry.setItemType(itemType);

        double reqWeight = req.weightGrams() != null ? req.weightGrams() : 0.0;
        if (itemType == DiaryItemType.PRODUCT) {
            if (req.productId() == null) {
                throw new BusinessValidationException("Для типа PRODUCT необходимо указать productId");
            }
            if (reqWeight < 1.0) {
                throw new BusinessValidationException("Укажите массу порции >= 1 г");
            }
            ProductEntity p = catalogService.findProduct(req.productId());
            var calc = nutritionService.calculatePortion(
                p.getCaloriesPer100g(), p.getProteinPer100g(), p.getFatPer100g(),
                p.getCarbsPer100g(), p.getFiberPer100g(), reqWeight
            );
            entry.setProductId(p.getId());
            entry.setItemName(p.getName());
            entry.setWeightGrams(calc.weightGrams());
            entry.setCalories(calc.calories());
            entry.setProtein(calc.protein());
            entry.setFat(calc.fat());
            entry.setCarbs(calc.carbs());
            entry.setFiber(calc.fiber());
        } else if (itemType == DiaryItemType.RECIPE) {
            if (req.recipeId() == null) {
                throw new BusinessValidationException("Для типа RECIPE необходимо указать recipeId");
            }
            if (reqWeight < 1.0) {
                throw new BusinessValidationException("Укажите массу порции >= 1 г");
            }
            RecipeEntity r = catalogService.findRecipe(req.recipeId());
            double safeTotalWeight = Math.max(1.0, r.getTotalWeightG());
            double factor = reqWeight / safeTotalWeight;
            double recipeFiber = r.getTotalFiber();
            if (recipeFiber <= 0.0 && !r.getIngredients().isEmpty()) {
                recipeFiber = r.getIngredients().stream()
                    .mapToDouble(ing -> (ing.getProduct().getFiberPer100g() * ing.getWeightGrams()) / 100.0)
                    .sum();
            }
            entry.setRecipeId(r.getId());
            entry.setItemName(r.getName());
            entry.setWeightGrams(nutritionService.round1(reqWeight));
            entry.setCalories(nutritionService.round1(r.getTotalCalories() * factor));
            entry.setProtein(nutritionService.round1(r.getTotalProtein() * factor));
            entry.setFat(nutritionService.round1(r.getTotalFat() * factor));
            entry.setCarbs(nutritionService.round1(r.getTotalCarbs() * factor));
            entry.setFiber(nutritionService.round1(recipeFiber * factor));
        } else {
            if (req.calories() == null || req.calories() < 1.0) {
                throw new BusinessValidationException("Укажите калорийность для быстрой записи (от 1 ккал)");
            }
            String title = (req.itemName() != null && !req.itemName().isBlank())
                ? req.itemName().trim()
                : "Быстрые калории";
            entry.setItemName(title);
            entry.setWeightGrams(reqWeight >= 1.0 ? nutritionService.round1(reqWeight) : 100.0);
            entry.setCalories(nutritionService.round1(req.calories()));
            entry.setProtein(nutritionService.round1(req.protein() != null ? req.protein() : 0.0));
            entry.setFat(nutritionService.round1(req.fat() != null ? req.fat() : 0.0));
            entry.setCarbs(nutritionService.round1(req.carbs() != null ? req.carbs() : 0.0));
            entry.setFiber(nutritionService.round1(req.fiber() != null ? req.fiber() : 0.0));
        }

        return toDiaryDto(diaryRepository.save(entry));
    }

    @Transactional
    public List<DiaryAndTrackingDtos.DiaryEntryDto> copyDiaryEntries(
        Long userId,
        DiaryAndTrackingDtos.CopyDiaryRequest req
    ) {
        validateDate(req.sourceDateIso());
        String sourceIso = req.sourceDateIso().trim();

        Set<String> targetSet = new java.util.LinkedHashSet<>();
        if (req.targetDateIsos() != null) {
            for (String rawDate : req.targetDateIsos()) {
                if (rawDate != null && !rawDate.isBlank()) {
                    validateDate(rawDate.trim());
                    targetSet.add(rawDate.trim());
                }
            }
        }
        if (req.targetDateIso() != null && !req.targetDateIso().isBlank()) {
            validateDate(req.targetDateIso().trim());
            targetSet.add(req.targetDateIso().trim());
        }
        if (targetSet.isEmpty()) {
            throw new BusinessValidationException("Выберите хотя бы одну целевую дату для копирования");
        }

        MealType filterMeal = (req.mealType() != null && !req.mealType().isBlank())
            ? parseEnum(MealType.class, req.mealType(), "приём пищи")
            : null;
        MealType destMeal = (req.targetMealType() != null && !req.targetMealType().isBlank())
            ? parseEnum(MealType.class, req.targetMealType(), "целевой приём пищи")
            : null;

        List<DiaryEntryEntity> source;
        DiaryEntryEntity singleSourceEntry = null;
        if (req.entryId() != null) {
            DiaryEntryEntity found = diaryRepository.findById(req.entryId())
                .orElseThrow(() -> new ResourceNotFoundException("Запись дневника с ID " + req.entryId() + " не найдена"));
            if (!found.getUser().getId().equals(userId)) {
                throw new ForbiddenOperationException("Нельзя копировать чужие записи дневника");
            }
            singleSourceEntry = found;
            source = List.of(found);
        } else {
            source = diaryRepository
                .findAllByUserIdAndDateIsoOrderByMealTypeAscTimeHhMmAscIdAsc(userId, sourceIso)
                .stream()
                .filter(e -> filterMeal == null || e.getMealType() == filterMeal)
                .toList();
        }

        if (source.isEmpty()) {
            throw new BusinessValidationException("За дату " + sourceIso + " нет позиций для копирования");
        }

        UserEntity user = authAndProfileService.findUser(userId);
        List<DiaryEntryEntity> copies = new ArrayList<>();
        for (String targetIso : targetSet) {
            for (DiaryEntryEntity src : source) {
                MealType effectiveDestMeal = destMeal != null ? destMeal : src.getMealType();
                if (targetIso.equals(src.getDateIso()) && effectiveDestMeal == src.getMealType()) {
                    if (targetSet.size() == 1 && (source.size() == 1 || destMeal == null)) {
                        throw new BusinessValidationException("Исходная и целевая даты копирования совпадают");
                    }
                    continue;
                }
                DiaryEntryEntity clone = new DiaryEntryEntity();
                clone.setUser(user);
                clone.setDateIso(targetIso);
                clone.setTimeHhMm(src.getTimeHhMm());
                clone.setMealType(effectiveDestMeal);
                clone.setItemType(src.getItemType());
                clone.setProductId(src.getProductId());
                clone.setRecipeId(src.getRecipeId());
                clone.setItemName(src.getItemName());
                clone.setWeightGrams(src.getWeightGrams());
                clone.setCalories(src.getCalories());
                clone.setProtein(src.getProtein());
                clone.setFat(src.getFat());
                clone.setCarbs(src.getCarbs());
                clone.setFiber(src.getFiber());
                copies.add(clone);
            }
        }
        if (copies.isEmpty()) {
            throw new BusinessValidationException("Выберите другую дату или другой приём пищи");
        }
        List<DiaryEntryEntity> saved = diaryRepository.saveAll(copies);
        if (Boolean.TRUE.equals(req.deleteSource()) && singleSourceEntry != null) {
            diaryRepository.delete(singleSourceEntry);
        }
        return saved.stream().map(this::toDiaryDto).toList();
    }

    @Transactional
    public DiaryAndTrackingDtos.DiaryEntryDto updateDiaryWeight(Long userId, Long entryId, double newWeightGrams) {
        DiaryEntryEntity entry = diaryRepository.findById(entryId)
            .orElseThrow(() -> new ResourceNotFoundException("Запись дневника с ID " + entryId + " не найдена"));
        if (!entry.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("Нельзя изменять чужие записи дневника");
        }
        double oldWeight = Math.max(1.0, entry.getWeightGrams());
        double factor = newWeightGrams / oldWeight;
        entry.setWeightGrams(nutritionService.round1(newWeightGrams));
        entry.setCalories(nutritionService.round1(entry.getCalories() * factor));
        entry.setProtein(nutritionService.round1(entry.getProtein() * factor));
        entry.setFat(nutritionService.round1(entry.getFat() * factor));
        entry.setCarbs(nutritionService.round1(entry.getCarbs() * factor));
        entry.setFiber(nutritionService.round1(entry.getFiber() * factor));
        return toDiaryDto(diaryRepository.save(entry));
    }

    @Transactional(readOnly = true)
    public DiaryAndTrackingDtos.DiaryInsightsDto getDiaryInsights(Long userId, String dateIso) {
        LocalDate targetDate = validateDate(dateIso);
        UserEntity user = authAndProfileService.findUser(userId);
        List<DiaryEntryEntity> dayEntries = diaryRepository
            .findAllByUserIdAndDateIsoOrderByMealTypeAscTimeHhMmAscIdAsc(userId, dateIso);
        double consumed = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCalories).sum();
        double prot = dayEntries.stream().mapToDouble(DiaryEntryEntity::getProtein).sum();
        double fat = dayEntries.stream().mapToDouble(DiaryEntryEntity::getFat).sum();
        double carbs = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCarbs).sum();
        double fiber = dayEntries.stream().mapToDouble(DiaryEntryEntity::getFiber).sum();
        int water = waterRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, dateIso)
            .stream().mapToInt(WaterLogEntity::getAmountMl).sum();
        double burned = activityRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, dateIso)
            .stream().mapToDouble(ActivityLogEntity::getCaloriesBurned).sum();

        var score = nutritionService.computeDailyNutritionScore(
            consumed, user.getDailyCaloriesTarget(), burned,
            prot, user.getProteinTargetG(), fat, user.getFatTargetG(), carbs, user.getCarbsTargetG(),
            fiber, water, user.getWaterTargetMl(), !dayEntries.isEmpty()
        );

        LocalDate today = LocalDate.now();
        List<DiaryEntryEntity> recent90 = diaryRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(
                userId, today.minusDays(90).toString(), today.toString()
            );
        Set<String> loggedDates = new HashSet<>();
        for (DiaryEntryEntity e : recent90) {
            loggedDates.add(e.getDateIso());
        }
        int streak = 0;
        LocalDate cursor = loggedDates.contains(today.toString()) ? today : today.minusDays(1);
        while (loggedDates.contains(cursor.toString())) {
            streak++;
            cursor = cursor.minusDays(1);
        }

        String from14 = today.minusDays(14).toString();
        List<DiaryEntryEntity> entries14 = diaryRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(userId, from14, today.toString());
        List<ActivityLogEntity> act14 = activityRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescIdDesc(userId, from14, today.toString());

        Map<String, Double> foodByDate14 = new HashMap<>();
        for (DiaryEntryEntity e : entries14) {
            foodByDate14.merge(e.getDateIso(), e.getCalories(), Double::sum);
        }
        Map<String, Double> burnedByDate14 = new HashMap<>();
        for (ActivityLogEntity a : act14) {
            burnedByDate14.merge(a.getDateIso(), a.getCaloriesBurned(), Double::sum);
        }

        List<Double> netDailyCalories = new ArrayList<>();
        double sumFood14 = 0.0;
        for (Map.Entry<String, Double> d : foodByDate14.entrySet()) {
            double food = d.getValue();
            double b = burnedByDate14.getOrDefault(d.getKey(), 0.0);
            sumFood14 += food;
            netDailyCalories.add(food - b);
        }
        double avgCalories = foodByDate14.isEmpty() ? 0.0 : nutritionService.round1(sumFood14 / foodByDate14.size());

        int age = nutritionService.calculateAgeYears(user.getBirthDateIso(), today);
        int tdee = nutritionService.calculateDailyTargets(
            user.getGender(), age, user.getHeightCm(), user.getWeightKg(), user.getActivityLevel(), user.getGoal()
        ).tdee();
        var forecast = nutritionService.computeGoalForecast(
            user.getWeightKg(), user.getTargetWeightKg(), tdee, netDailyCalories, today
        );

        return new DiaryAndTrackingDtos.DiaryInsightsDto(
            targetDate.toString(),
            streak,
            score.score(),
            score.label(),
            score.calorieScore(),
            score.macroScore(),
            score.waterScore(),
            score.fiberScore(),
            nutritionService.round1(consumed),
            nutritionService.round1(burned),
            nutritionService.round1(fiber),
            30,
            forecast.daysToGoal(),
            forecast.forecastDateIso(),
            forecast.summary(),
            avgCalories
        );
    }

    @Transactional
    public void deleteDiaryEntry(Long userId, Long entryId) {
        DiaryEntryEntity entry = diaryRepository.findById(entryId)
            .orElseThrow(() -> new ResourceNotFoundException("Запись дневника с ID " + entryId + " не найдена"));
        if (!entry.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("Нельзя удалять чужие записи дневника");
        }
        diaryRepository.delete(entry);
    }

    // --- Вода ---

    @Transactional(readOnly = true)
    public List<DiaryAndTrackingDtos.WaterLogDto> getWaterLogs(Long userId, String dateIso) {
        validateDate(dateIso);
        return waterRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, dateIso)
            .stream().map(w -> new DiaryAndTrackingDtos.WaterLogDto(w.getId(), w.getDateIso(), w.getAmountMl(), w.getTimeHhMm()))
            .toList();
    }

    @Transactional
    public DiaryAndTrackingDtos.WaterLogDto addWater(Long userId, DiaryAndTrackingDtos.AddWaterRequest req) {
        validateDate(req.dateIso());
        UserEntity user = authAndProfileService.findUser(userId);
        WaterLogEntity log = new WaterLogEntity();
        log.setUser(user);
        log.setDateIso(req.dateIso());
        log.setAmountMl(req.amountMl());
        log.setTimeHhMm(LocalTime.now().format(TIME_FORMATTER));
        WaterLogEntity saved = waterRepository.save(log);
        return new DiaryAndTrackingDtos.WaterLogDto(saved.getId(), saved.getDateIso(), saved.getAmountMl(), saved.getTimeHhMm());
    }

    @Transactional
    public List<DiaryAndTrackingDtos.WaterLogDto> setWaterTotal(
        Long userId,
        DiaryAndTrackingDtos.SetWaterRequest req
    ) {
        validateDate(req.dateIso());
        UserEntity user = authAndProfileService.findUser(userId);
        List<WaterLogEntity> existing = waterRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, req.dateIso());
        if (!existing.isEmpty()) {
            waterRepository.deleteAll(existing);
        }
        if (req.amountMl() > 0) {
            WaterLogEntity log = new WaterLogEntity();
            log.setUser(user);
            log.setDateIso(req.dateIso().trim());
            log.setAmountMl(req.amountMl());
            log.setTimeHhMm(LocalTime.now().format(TIME_FORMATTER));
            waterRepository.save(log);
        }
        return getWaterLogs(userId, req.dateIso());
    }

    @Transactional
    public void deleteWaterLog(Long userId, Long waterLogId) {
        WaterLogEntity log = waterRepository.findById(waterLogId)
            .orElseThrow(() -> new ResourceNotFoundException("Запись воды с ID " + waterLogId + " не найдена"));
        if (!log.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("Нельзя удалять чужие записи водного баланса");
        }
        waterRepository.delete(log);
    }

    // --- Замеры тела ---

    @Transactional(readOnly = true)
    public List<DiaryAndTrackingDtos.BodyMeasurementDto> getMeasurements(Long userId) {
        return measurementRepository.findAllByUserIdOrderByDateIsoDescIdDesc(userId)
            .stream().map(this::toMeasurementDto).toList();
    }

    @Transactional
    public DiaryAndTrackingDtos.BodyMeasurementDto addMeasurement(Long userId, DiaryAndTrackingDtos.AddMeasurementRequest req) {
        validateDate(req.dateIso());
        UserEntity user = authAndProfileService.findUser(userId);
        BodyMeasurementEntity m = new BodyMeasurementEntity();
        m.setUser(user);
        m.setDateIso(req.dateIso());
        m.setWeightKg(req.weightKg());
        m.setShouldersCm(req.shouldersCm());
        m.setChestCm(req.chestCm());
        m.setArmsCm(req.armsCm());
        m.setWaistCm(req.waistCm());
        m.setAbdomenCm(req.abdomenCm());
        m.setHipsCm(req.hipsCm());
        m.setThighCm(req.thighCm());
        m.fillMissingCircumferencesFrom(measurementRepository.findAllByUserIdOrderByDateIsoDescIdDesc(userId));
        user.setWeightKg(req.weightKg());
        return toMeasurementDto(measurementRepository.save(m));
    }

    @Transactional
    public void deleteMeasurement(Long userId, Long measurementId) {
        BodyMeasurementEntity m = measurementRepository.findById(measurementId)
            .orElseThrow(() -> new ResourceNotFoundException("Замер тела с ID " + measurementId + " не найден"));
        if (!m.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("Нельзя удалять чужие замеры тела");
        }
        measurementRepository.delete(m);
    }

    // --- Физическая активность и сожжённые калории ---

    @Transactional(readOnly = true)
    public List<DiaryAndTrackingDtos.ActivityLogDto> getActivities(Long userId, String dateIso) {
        validateDate(dateIso);
        return activityRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, dateIso)
            .stream().map(this::toActivityDto).toList();
    }

    @Transactional
    public DiaryAndTrackingDtos.ActivityLogDto addActivity(
        Long userId,
        DiaryAndTrackingDtos.CreateActivityRequest req
    ) {
        validateDate(req.dateIso());
        UserEntity user = authAndProfileService.findUser(userId);
        ActivityType type = parseEnum(ActivityType.class, req.activityType(), "вид активности");
        double burned = (req.caloriesOverride() != null && req.caloriesOverride() > 0)
            ? nutritionService.round1(req.caloriesOverride())
            : nutritionService.calculateActivityCalories(type, req.durationMin(), user.getWeightKg());

        ActivityLogEntity entity = new ActivityLogEntity();
        entity.setUser(user);
        entity.setDateIso(req.dateIso().trim());
        entity.setTimeHhMm(
            (req.timeHhMm() != null && !req.timeHhMm().isBlank())
                ? req.timeHhMm().trim()
                : LocalTime.now().format(TIME_FORMATTER)
        );
        entity.setActivityType(type);
        entity.setTitle(
            (req.title() != null && !req.title().isBlank()) ? req.title().trim() : type.getDisplayName()
        );
        entity.setDurationMin(req.durationMin());
        entity.setCaloriesBurned(burned);
        return toActivityDto(activityRepository.save(entity));
    }

    @Transactional
    public void deleteActivity(Long userId, Long activityId) {
        ActivityLogEntity entity = activityRepository.findById(activityId)
            .orElseThrow(() -> new ResourceNotFoundException("Запись активности с ID " + activityId + " не найдена"));
        if (!entity.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("Нельзя удалять чужие записи активности");
        }
        activityRepository.delete(entity);
    }

    // --- Заметки и самочувствие за день ---

    @Transactional(readOnly = true)
    public DiaryAndTrackingDtos.DailyNoteDto getDailyNote(Long userId, String dateIso) {
        validateDate(dateIso);
        return noteRepository.findByUserIdAndDateIso(userId, dateIso.trim())
            .map(n -> new DiaryAndTrackingDtos.DailyNoteDto(
                n.getId(), n.getDateIso(), n.getSleepHours(), n.getEnergyLevel(), n.getMood(), n.getNoteText()
            ))
            .orElseGet(() -> new DiaryAndTrackingDtos.DailyNoteDto(null, dateIso.trim(), null, null, null, ""));
    }

    @Transactional
    public DiaryAndTrackingDtos.DailyNoteDto upsertDailyNote(
        Long userId,
        DiaryAndTrackingDtos.UpsertDailyNoteRequest req
    ) {
        validateDate(req.dateIso());
        String date = req.dateIso().trim();
        UserEntity user = authAndProfileService.findUser(userId);
        DailyNoteEntity note = noteRepository.findByUserIdAndDateIso(userId, date)
            .orElseGet(() -> {
                DailyNoteEntity created = new DailyNoteEntity();
                created.setUser(user);
                created.setDateIso(date);
                return created;
            });
        note.setSleepHours(req.sleepHours());
        note.setEnergyLevel(req.energyLevel());
        note.setMood(req.mood() != null && !req.mood().isBlank() ? req.mood().trim() : null);
        note.setNoteText(req.noteText() != null ? req.noteText().trim() : "");
        DailyNoteEntity saved = noteRepository.save(note);
        return new DiaryAndTrackingDtos.DailyNoteDto(
            saved.getId(), saved.getDateIso(), saved.getSleepHours(), saved.getEnergyLevel(), saved.getMood(), saved.getNoteText()
        );
    }

    // --- Интервальное голодание ---

    @Transactional(readOnly = true)
    public DiaryAndTrackingDtos.FastingStateDto getFastingState(Long userId) {
        return fastingRepository.findByUserId(userId)
            .map(f -> new DiaryAndTrackingDtos.FastingStateDto(
                f.getProtocol(), f.getFastingHours(), f.getEatingHours(), f.isActive(), f.getStartedAtEpochMs()
            ))
            .orElseGet(() -> new DiaryAndTrackingDtos.FastingStateDto("16:8", 16, 8, false, null));
    }

    @Transactional
    public DiaryAndTrackingDtos.FastingStateDto updateFastingState(
        Long userId,
        DiaryAndTrackingDtos.UpdateFastingStateRequest req
    ) {
        UserEntity user = authAndProfileService.findUser(userId);
        FastingSessionEntity entity = fastingRepository.findByUserId(userId)
            .orElseGet(() -> {
                FastingSessionEntity created = new FastingSessionEntity();
                created.setUser(user);
                return created;
            });
        entity.setProtocol(req.protocol().trim());
        entity.setFastingHours(req.fastingHours());
        entity.setEatingHours(req.eatingHours());
        entity.setActive(req.active());
        entity.setStartedAtEpochMs(
            req.active()
                ? (req.startedAtEpochMs() != null ? req.startedAtEpochMs() : System.currentTimeMillis())
                : null
        );
        FastingSessionEntity saved = fastingRepository.save(entity);
        return new DiaryAndTrackingDtos.FastingStateDto(
            saved.getProtocol(), saved.getFastingHours(), saved.getEatingHours(), saved.isActive(), saved.getStartedAtEpochMs()
        );
    }

    public DiaryAndTrackingDtos.DiaryEntryDto toDiaryDto(DiaryEntryEntity e) {
        return new DiaryAndTrackingDtos.DiaryEntryDto(
            e.getId(),
            e.getDateIso(),
            e.getTimeHhMm(),
            e.getMealType().name(),
            e.getItemType().name(),
            e.getProductId(),
            e.getRecipeId(),
            e.getItemName(),
            e.getWeightGrams(),
            e.getCalories(),
            e.getProtein(),
            e.getFat(),
            e.getCarbs(),
            e.getFiber()
        );
    }

    private DiaryAndTrackingDtos.ActivityLogDto toActivityDto(ActivityLogEntity a) {
        return new DiaryAndTrackingDtos.ActivityLogDto(
            a.getId(),
            a.getDateIso(),
            a.getTimeHhMm(),
            a.getActivityType().name(),
            a.getActivityType().getDisplayName(),
            a.getTitle(),
            a.getDurationMin(),
            a.getCaloriesBurned()
        );
    }

    private DiaryAndTrackingDtos.BodyMeasurementDto toMeasurementDto(BodyMeasurementEntity m) {
        return new DiaryAndTrackingDtos.BodyMeasurementDto(
            m.getId(),
            m.getDateIso(),
            m.getWeightKg(),
            m.getShouldersCm(),
            m.getChestCm(),
            m.getArmsCm(),
            m.getWaistCm(),
            m.getAbdomenCm(),
            m.getHipsCm(),
            m.getThighCm()
        );
    }

    private LocalDate validateDate(String dateIso) {
        try {
            return LocalDate.parse(dateIso.trim());
        } catch (Exception ex) {
            throw new BusinessValidationException("Некорректный формат даты (ожидается yyyy-MM-dd): " + dateIso);
        }
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String fieldLabel) {
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase());
        } catch (Exception ex) {
            throw new BusinessValidationException("Недопустимое значение поля «" + fieldLabel + "»: " + raw);
        }
    }
}
