package ru.zonin.caloriecalc.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.zonin.caloriecalc.domain.entity.BodyMeasurementEntity;
import ru.zonin.caloriecalc.domain.entity.DiaryEntryEntity;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.entity.WaterLogEntity;
import ru.zonin.caloriecalc.domain.enums.DiaryItemType;
import ru.zonin.caloriecalc.domain.enums.MealType;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.exception.ForbiddenOperationException;
import ru.zonin.caloriecalc.exception.ResourceNotFoundException;
import ru.zonin.caloriecalc.repository.BodyMeasurementRepository;
import ru.zonin.caloriecalc.repository.DiaryEntryRepository;
import ru.zonin.caloriecalc.repository.WaterLogRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Сервис ведения дневника питания, водного баланса и замеров тела.
 */
@Service
public class DiaryAndTrackingService {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final DiaryEntryRepository diaryRepository;
    private final WaterLogRepository waterRepository;
    private final BodyMeasurementRepository measurementRepository;
    private final AuthAndProfileService authAndProfileService;
    private final CatalogAndRecipeService catalogService;
    private final NutritionCalculationService nutritionService;

    public DiaryAndTrackingService(
        DiaryEntryRepository diaryRepository,
        WaterLogRepository waterRepository,
        BodyMeasurementRepository measurementRepository,
        AuthAndProfileService authAndProfileService,
        CatalogAndRecipeService catalogService,
        NutritionCalculationService nutritionService
    ) {
        this.diaryRepository = diaryRepository;
        this.waterRepository = waterRepository;
        this.measurementRepository = measurementRepository;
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

        Map<String, List<DiaryEntryEntity>> grouped = new LinkedHashMap<>();
        for (DiaryEntryEntity e : entries) {
            grouped.computeIfAbsent(e.getDateIso(), k -> new ArrayList<>()).add(e);
        }

        List<DiaryAndTrackingDtos.DailySummaryDto> result = new ArrayList<>();
        for (Map.Entry<String, List<DiaryEntryEntity>> entry : grouped.entrySet()) {
            String date = entry.getKey();
            List<DiaryEntryEntity> dayEntries = entry.getValue();
            double cal = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCalories).sum();
            double prot = dayEntries.stream().mapToDouble(DiaryEntryEntity::getProtein).sum();
            double fat = dayEntries.stream().mapToDouble(DiaryEntryEntity::getFat).sum();
            double carbs = dayEntries.stream().mapToDouble(DiaryEntryEntity::getCarbs).sum();
            int water = waterRepository.findAllByUserIdAndDateIsoOrderByIdDesc(userId, date)
                .stream().mapToInt(WaterLogEntity::getAmountMl).sum();
            result.add(new DiaryAndTrackingDtos.DailySummaryDto(
                date,
                nutritionService.round1(cal),
                nutritionService.round1(prot),
                nutritionService.round1(fat),
                nutritionService.round1(carbs),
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

        if (itemType == DiaryItemType.PRODUCT) {
            if (req.productId() == null) {
                throw new BusinessValidationException("Для типа PRODUCT необходимо указать productId");
            }
            ProductEntity p = catalogService.findProduct(req.productId());
            var calc = nutritionService.calculatePortion(
                p.getCaloriesPer100g(), p.getProteinPer100g(), p.getFatPer100g(), p.getCarbsPer100g(), req.weightGrams()
            );
            entry.setProductId(p.getId());
            entry.setItemName(p.getName());
            entry.setWeightGrams(calc.weightGrams());
            entry.setCalories(calc.calories());
            entry.setProtein(calc.protein());
            entry.setFat(calc.fat());
            entry.setCarbs(calc.carbs());
        } else {
            if (req.recipeId() == null) {
                throw new BusinessValidationException("Для типа RECIPE необходимо указать recipeId");
            }
            RecipeEntity r = catalogService.findRecipe(req.recipeId());
            double safeTotalWeight = Math.max(1.0, r.getTotalWeightG());
            double factor = req.weightGrams() / safeTotalWeight;
            entry.setRecipeId(r.getId());
            entry.setItemName(r.getName());
            entry.setWeightGrams(nutritionService.round1(req.weightGrams()));
            entry.setCalories(nutritionService.round1(r.getTotalCalories() * factor));
            entry.setProtein(nutritionService.round1(r.getTotalProtein() * factor));
            entry.setFat(nutritionService.round1(r.getTotalFat() * factor));
            entry.setCarbs(nutritionService.round1(r.getTotalCarbs() * factor));
        }

        return toDiaryDto(diaryRepository.save(entry));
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
        return toDiaryDto(diaryRepository.save(entry));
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
            e.getCarbs()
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
