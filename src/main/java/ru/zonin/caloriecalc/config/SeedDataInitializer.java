package ru.zonin.caloriecalc.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import ru.zonin.caloriecalc.domain.entity.ActivityLogEntity;
import ru.zonin.caloriecalc.domain.entity.BodyMeasurementEntity;
import ru.zonin.caloriecalc.domain.entity.CategoryEntity;
import ru.zonin.caloriecalc.domain.entity.DailyNoteEntity;
import ru.zonin.caloriecalc.domain.entity.DiaryEntryEntity;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeIngredientEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.entity.WaterLogEntity;
import ru.zonin.caloriecalc.domain.enums.ActivityLevel;
import ru.zonin.caloriecalc.domain.enums.ActivityType;
import ru.zonin.caloriecalc.domain.enums.CategoryType;
import ru.zonin.caloriecalc.domain.enums.DiaryItemType;
import ru.zonin.caloriecalc.domain.enums.FitnessGoal;
import ru.zonin.caloriecalc.domain.enums.Gender;
import ru.zonin.caloriecalc.domain.enums.MealType;
import ru.zonin.caloriecalc.domain.enums.UserRole;
import ru.zonin.caloriecalc.repository.ActivityLogRepository;
import ru.zonin.caloriecalc.repository.BodyMeasurementRepository;
import ru.zonin.caloriecalc.repository.CategoryRepository;
import ru.zonin.caloriecalc.repository.DailyNoteRepository;
import ru.zonin.caloriecalc.repository.DiaryEntryRepository;
import ru.zonin.caloriecalc.repository.ProductRepository;
import ru.zonin.caloriecalc.repository.RecipeRepository;
import ru.zonin.caloriecalc.repository.UserRepository;
import ru.zonin.caloriecalc.repository.WaterLogRepository;
import ru.zonin.caloriecalc.service.NutritionCalculationService;

import javax.sql.DataSource;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Начальное заполнение PostgreSQL демонстрационными пользователями, категориями,
 * справочником продуктов, рецептами и историей приёмов пищи при пустой базе данных.
 */
@Component
public class SeedDataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final RecipeRepository recipeRepository;
    private final DiaryEntryRepository diaryRepository;
    private final WaterLogRepository waterRepository;
    private final BodyMeasurementRepository measurementRepository;
    private final ActivityLogRepository activityRepository;
    private final DailyNoteRepository noteRepository;
    private final PasswordEncoder passwordEncoder;
    private final NutritionCalculationService nutritionService;
    private final DataSource dataSource;
    private final TransactionTemplate transactionTemplate;

    public SeedDataInitializer(
        UserRepository userRepository,
        CategoryRepository categoryRepository,
        ProductRepository productRepository,
        RecipeRepository recipeRepository,
        DiaryEntryRepository diaryRepository,
        WaterLogRepository waterRepository,
        BodyMeasurementRepository measurementRepository,
        ActivityLogRepository activityRepository,
        DailyNoteRepository noteRepository,
        PasswordEncoder passwordEncoder,
        NutritionCalculationService nutritionService,
        DataSource dataSource,
        TransactionTemplate transactionTemplate
    ) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.recipeRepository = recipeRepository;
        this.diaryRepository = diaryRepository;
        this.waterRepository = waterRepository;
        this.measurementRepository = measurementRepository;
        this.activityRepository = activityRepository;
        this.noteRepository = noteRepository;
        this.passwordEncoder = passwordEncoder;
        this.nutritionService = nutritionService;
        this.dataSource = dataSource;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(String... args) {
        ensurePostgresEnumConstraints();
        transactionTemplate.executeWithoutResult(status -> {
            if (userRepository.count() == 0) {
                seedInitialDemoDataset();
            }
            syncBundledCatalogProducts();
        });
    }

    /**
     * Обновляет устаревшие CHECK-ограничения enum-столбцов в существующей БД PostgreSQL
     * (например, добавляет 'QUICK' в diary_entries_item_type_check, т. к. Hibernate ddl-auto=update
     * не пересоздаёт CHECK-ограничения при расширении enum).
     */
    private void ensurePostgresEnumConstraints() {
        try (Connection conn = dataSource.getConnection()) {
            String dbProduct = conn.getMetaData().getDatabaseProductName();
            if (dbProduct == null || !dbProduct.toLowerCase(Locale.ROOT).contains("postgres")) {
                return;
            }
            conn.setAutoCommit(true);
            syncPgEnumConstraint(conn, "diary_entries", "item_type", "diary_entries_item_type_check",
                List.of("PRODUCT", "RECIPE", "QUICK"));
            syncPgEnumConstraint(conn, "diary_entries", "meal_type", "diary_entries_meal_type_check",
                List.of("BREAKFAST", "LUNCH", "DINNER", "SNACK"));
            syncPgEnumConstraint(conn, "activity_logs", "activity_type", "activity_logs_activity_type_check",
                List.of("WALKING", "RUNNING", "GYM", "CYCLING", "SWIMMING", "OTHER"));
            syncPgEnumConstraint(conn, "categories", "type", "categories_type_check",
                List.of("PRODUCT", "RECIPE"));
        } catch (Exception ex) {
            throw new IllegalStateException("Не удалось обновить CHECK-ограничения PostgreSQL", ex);
        }
    }

    private void syncPgEnumConstraint(
        Connection conn,
        String tableName,
        String columnName,
        String constraintName,
        List<String> allowedValues
    ) throws Exception {
        try (PreparedStatement existsPs = conn.prepareStatement("SELECT to_regclass(?)")) {
            existsPs.setString(1, tableName);
            try (ResultSet existsRs = existsPs.executeQuery()) {
                if (!existsRs.next() || existsRs.getObject(1) == null) {
                    return;
                }
            }
        }
        List<String> oldConstraints = new ArrayList<>();
        String findSql = """
            SELECT c.conname
            FROM pg_constraint c
            JOIN pg_class t ON c.conrelid = t.oid
            WHERE t.oid = to_regclass(?)
              AND c.contype = 'c'
              AND pg_get_constraintdef(c.oid) ILIKE ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(findSql)) {
            ps.setString(1, tableName);
            ps.setString(2, "%" + columnName + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    oldConstraints.add(rs.getString(1));
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            for (String oldName : oldConstraints) {
                st.execute("ALTER TABLE " + tableName + " DROP CONSTRAINT IF EXISTS \"" + oldName.replace("\"", "\"\"") + "\"");
            }
            st.execute("ALTER TABLE " + tableName + " DROP CONSTRAINT IF EXISTS " + constraintName);
            String joined = String.join(", ", allowedValues.stream().map(v -> "'" + v + "'").toList());
            st.execute("ALTER TABLE " + tableName + " ADD CONSTRAINT " + constraintName
                + " CHECK (" + columnName + " IN (" + joined + "))");
        }
    }

    private void seedInitialDemoDataset() {

        LocalDate today = LocalDate.now();
        var userTargets = nutritionService.calculateDailyTargets(
            Gender.MALE, 23, 181, 78.5, ActivityLevel.MODERATE, FitnessGoal.MAINTAIN
        );

        UserEntity demoUser = new UserEntity();
        demoUser.setEmail("m.zonin@mail.ru");
        demoUser.setPasswordHash(passwordEncoder.encode("User123"));
        demoUser.setFullName("Михаил Зонин");
        demoUser.setRole(UserRole.USER);
        demoUser.setGender(Gender.MALE);
        demoUser.setBirthDateIso("2003-02-05");
        demoUser.setHeightCm(181);
        demoUser.setWeightKg(78.5);
        demoUser.setTargetWeightKg(75.0);
        demoUser.setGoal(FitnessGoal.MAINTAIN);
        demoUser.setActivityLevel(ActivityLevel.MODERATE);
        demoUser.setDailyCaloriesTarget(userTargets.caloriesTarget());
        demoUser.setProteinTargetG(userTargets.proteinTargetG());
        demoUser.setFatTargetG(userTargets.fatTargetG());
        demoUser.setCarbsTargetG(userTargets.carbsTargetG());
        demoUser.setWaterTargetMl(userTargets.waterTargetMl());
        demoUser.setOnboardingCompleted(true);
        demoUser.setActive(true);
        demoUser.setCreatedAtIso(today.minusDays(14).toString());
        demoUser = userRepository.save(demoUser);

        UserEntity adminUser = new UserEntity();
        adminUser.setEmail("admin@caloriecalc.ru");
        adminUser.setPasswordHash(passwordEncoder.encode("Admin123"));
        adminUser.setFullName("Администратор системы");
        adminUser.setRole(UserRole.ADMIN);
        adminUser.setGender(Gender.FEMALE);
        adminUser.setBirthDateIso("1998-06-15");
        adminUser.setHeightCm(168);
        adminUser.setWeightKg(60.0);
        adminUser.setTargetWeightKg(60.0);
        adminUser.setGoal(FitnessGoal.MAINTAIN);
        adminUser.setActivityLevel(ActivityLevel.LIGHT);
        var adminTargets = nutritionService.calculateDailyTargets(
            Gender.FEMALE, 28, 168, 60.0, ActivityLevel.LIGHT, FitnessGoal.MAINTAIN
        );
        adminUser.setDailyCaloriesTarget(adminTargets.caloriesTarget());
        adminUser.setProteinTargetG(adminTargets.proteinTargetG());
        adminUser.setFatTargetG(adminTargets.fatTargetG());
        adminUser.setCarbsTargetG(adminTargets.carbsTargetG());
        adminUser.setWaterTargetMl(adminTargets.waterTargetMl());
        adminUser.setOnboardingCompleted(true);
        adminUser.setActive(true);
        adminUser.setCreatedAtIso(today.minusDays(30).toString());
        adminUser = userRepository.save(adminUser);

        // Категории
        CategoryEntity catGrains = categoryRepository.save(new CategoryEntity("Крупы и злаки", CategoryType.PRODUCT, "grain"));
        CategoryEntity catMeat = categoryRepository.save(new CategoryEntity("Мясо и птица", CategoryType.PRODUCT, "meat"));
        CategoryEntity catFish = categoryRepository.save(new CategoryEntity("Рыба и морепродукты", CategoryType.PRODUCT, "fish"));
        CategoryEntity catDairy = categoryRepository.save(new CategoryEntity("Молочные и яйца", CategoryType.PRODUCT, "dairy"));
        CategoryEntity catVeggies = categoryRepository.save(new CategoryEntity("Овощи и зелень", CategoryType.PRODUCT, "veg"));
        CategoryEntity catFruits = categoryRepository.save(new CategoryEntity("Фрукты и ягоды", CategoryType.PRODUCT, "fruit"));
        CategoryEntity catOils = categoryRepository.save(new CategoryEntity("Орехи, масла, соусы", CategoryType.PRODUCT, "oil"));

        CategoryEntity recBreakfast = categoryRepository.save(new CategoryEntity("Завтраки", CategoryType.RECIPE, "breakfast"));
        CategoryEntity recMain = categoryRepository.save(new CategoryEntity("Основные блюда", CategoryType.RECIPE, "main"));
        CategoryEntity recSalad = categoryRepository.save(new CategoryEntity("Салаты", CategoryType.RECIPE, "salad"));

        // Продукты (часть позиций со штрихкодами EAN-13 для мгновенного поиска сканером)
        ProductEntity oats = saveProduct("Овсяные хлопья Геркулес", catGrains, 352, 12.3, 6.2, 61.8, 8.0, 60, adminUser.getId(), "4607025390011");
        ProductEntity rice = saveProduct("Рис варёный", catGrains, 116, 2.8, 0.4, 24.6, 0.4, 200, adminUser.getId(), null);
        ProductEntity buckwheat = saveProduct("Гречневая крупа (сухая)", catGrains, 313, 12.6, 3.3, 62.1, 11.3, 80, adminUser.getId(), null);
        ProductEntity chicken = saveProduct("Куриное филе (грудка)", catMeat, 113, 23.6, 1.9, 0.4, 0.0, 150, adminUser.getId(), null);
        ProductEntity turkey = saveProduct("Филе индейки", catMeat, 115, 24.0, 1.5, 0.2, 0.0, 150, adminUser.getId(), null);
        ProductEntity salmon = saveProduct("Лосось свежий", catFish, 208, 20.4, 13.4, 0.0, 0.0, 150, adminUser.getId(), null);
        ProductEntity tuna = saveProduct("Тунец в собственном соку", catFish, 96, 21.0, 1.0, 0.0, 0.0, 120, adminUser.getId(), null);
        ProductEntity egg = saveProduct("Яйцо куриное", catDairy, 147, 12.6, 9.9, 0.8, 0.0, 100, adminUser.getId(), null);
        ProductEntity milk = saveProduct("Молоко 2.5%", catDairy, 52, 2.9, 2.5, 4.7, 0.0, 200, adminUser.getId(), "4607025390028");
        ProductEntity cottageCheese = saveProduct("Творог 5%", catDairy, 121, 17.2, 5.0, 1.8, 0.0, 180, adminUser.getId(), null);
        ProductEntity broccoli = saveProduct("Брокколи", catVeggies, 34, 2.8, 0.4, 6.6, 2.6, 150, adminUser.getId(), null);
        ProductEntity tomato = saveProduct("Помидоры свежие", catVeggies, 20, 0.9, 0.2, 3.9, 1.2, 150, adminUser.getId(), null);
        ProductEntity banana = saveProduct("Банан", catFruits, 89, 1.1, 0.3, 22.8, 2.6, 120, adminUser.getId(), "4607025390035");
        ProductEntity blueberry = saveProduct("Черника / голубика", catFruits, 57, 0.7, 0.3, 12.1, 2.4, 80, adminUser.getId(), null);
        ProductEntity oliveOil = saveProduct("Масло оливковое Extra Virgin", catOils, 884, 0.0, 100.0, 0.0, 0.0, 10, adminUser.getId(), null);

        // Рецепты
        RecipeEntity oatmeal = saveRecipe(
            "Овсяная каша с бананом и ягодами",
            "Сварите хлопья на молоке 5 минут, добавьте банан и голубику.",
            recBreakfast, demoUser, true, true, 1, 10,
            List.of(new RecipePart(oats, 60), new RecipePart(milk, 180), new RecipePart(banana, 90), new RecipePart(blueberry, 50))
        );

        RecipeEntity chickenBowl = saveRecipe(
            "Куриное филе с рисом и брокколи",
            "Запечённая грудка с рисом, брокколи на пару и оливковым маслом.",
            recMain, demoUser, true, true, 2, 25,
            List.of(new RecipePart(chicken, 300), new RecipePart(rice, 320), new RecipePart(broccoli, 200), new RecipePart(oliveOil, 10))
        );

        RecipeEntity tunaSalad = saveRecipe(
            "Белковый салат с тунцом и яйцом",
            "Смешайте тунец, нарезанные отварные яйца, помидоры и заправьте оливковым маслом.",
            recSalad, demoUser, true, false, 1, 10,
            List.of(new RecipePart(tuna, 120), new RecipePart(egg, 100), new RecipePart(tomato, 140), new RecipePart(oliveOil, 5))
        );

        // Дневник за сегодня и вчера
        saveRecipeDiary(demoUser, today.toString(), "08:30", MealType.BREAKFAST, oatmeal, oatmeal.getTotalWeightG());
        saveRecipeDiary(demoUser, today.toString(), "13:15", MealType.LUNCH, chickenBowl, chickenBowl.getTotalWeightG() / 2.0);
        saveProductDiary(demoUser, today.minusDays(1).toString(), "16:20", MealType.SNACK, cottageCheese, 180);
        saveRecipeDiary(demoUser, today.minusDays(1).toString(), "19:00", MealType.DINNER, tunaSalad, tunaSalad.getTotalWeightG());
        saveProductDiary(demoUser, today.minusDays(1).toString(), "08:45", MealType.BREAKFAST, buckwheat, 70);
        saveProductDiary(demoUser, today.minusDays(2).toString(), "13:00", MealType.LUNCH, turkey, 160);
        saveProductDiary(demoUser, today.minusDays(2).toString(), "19:20", MealType.DINNER, salmon, 150);

        WaterLogEntity w = new WaterLogEntity();
        w.setUser(demoUser);
        w.setDateIso(today.toString());
        w.setAmountMl(500);
        w.setTimeHhMm("11:00");
        waterRepository.save(w);

        BodyMeasurementEntity m = new BodyMeasurementEntity();
        m.setUser(demoUser);
        m.setDateIso(today.toString());
        m.setWeightKg(78.5);
        m.setChestCm(98.0);
        m.setWaistCm(89.0);
        m.setHipsCm(99.0);
        measurementRepository.save(m);

        ActivityLogEntity act = new ActivityLogEntity();
        act.setUser(demoUser);
        act.setDateIso(today.toString());
        act.setTimeHhMm("18:30");
        act.setActivityType(ActivityType.WALKING);
        act.setTitle("Вечерняя прогулка");
        act.setDurationMin(35);
        act.setCaloriesBurned(nutritionService.calculateActivityCalories(ActivityType.WALKING, 35, 78.5));
        activityRepository.save(act);

        DailyNoteEntity note = new DailyNoteEntity();
        note.setUser(demoUser);
        note.setDateIso(today.toString());
        note.setSleepHours(7.5);
        note.setEnergyLevel(4);
        note.setMood("GOOD");
        note.setNoteText("Хорошее самочувствие, держу баланс БЖУ и воды.");
        noteRepository.save(note);
    }

    /**
     * Идемпотентно дополняет существующую базу расширенным справочником продуктов с КБЖУ и штрихкодами,
     * сохраняя все пользовательские позиции и исходные ID.
     */
    private void syncBundledCatalogProducts() {
        Long adminId = userRepository.findAll().stream()
            .filter(u -> u.getRole() == UserRole.ADMIN)
            .map(UserEntity::getId)
            .findFirst()
            .orElse(null);

        Map<String, CategoryEntity> categoryMap = new HashMap<>();
        for (CategoryEntity cat : categoryRepository.findAllByTypeOrderByNameAsc(CategoryType.PRODUCT)) {
            categoryMap.put(cat.getName().toLowerCase(Locale.ROOT), cat);
        }

        List<ProductEntity> existingProducts = productRepository.findAll();
        Map<String, ProductEntity> byName = new HashMap<>();
        Set<String> usedBarcodes = new HashSet<>();
        for (ProductEntity p : existingProducts) {
            byName.put(p.getName().trim().toLowerCase(Locale.ROOT), p);
            if (p.getBarcode() != null && !p.getBarcode().isBlank()) {
                usedBarcodes.add(p.getBarcode().trim());
            }
        }

        // Гарантируем штрихкоды у базовых демонстрационных позиций при обновлении существующей БД
        Map<String, String> coreBarcodes = Map.of(
            "овсяные хлопья геркулес", "4607025390011",
            "молоко 2.5%", "4607025390028",
            "банан", "4607025390035"
        );
        for (var entry : coreBarcodes.entrySet()) {
            ProductEntity p = byName.get(entry.getKey());
            if (p != null && (p.getBarcode() == null || p.getBarcode().isBlank()) && usedBarcodes.add(entry.getValue())) {
                p.setBarcode(entry.getValue());
                productRepository.save(p);
            }
        }

        ClassPathResource resource = new ClassPathResource("data/products_catalog_ru.json");
        if (!resource.exists()) return;

        try (InputStream is = resource.getInputStream()) {
            JsonNode array = new ObjectMapper().readTree(is);
            if (array == null || !array.isArray()) return;
            for (JsonNode item : array) {
                String name = item.path("name").asText("").trim();
                String catName = item.path("category").asText("").trim();
                if (name.isEmpty() || catName.isEmpty()) continue;

                String barcode = item.hasNonNull("barcode") ? item.path("barcode").asText("").trim() : null;
                if (barcode != null && barcode.isEmpty()) barcode = null;

                String nameKey = name.toLowerCase(Locale.ROOT);
                ProductEntity existing = byName.get(nameKey);
                if (existing != null) {
                    if (barcode != null && (existing.getBarcode() == null || existing.getBarcode().isBlank()) && usedBarcodes.add(barcode)) {
                        existing.setBarcode(barcode);
                        productRepository.save(existing);
                    }
                    continue;
                }
                if (barcode != null && usedBarcodes.contains(barcode)) {
                    continue;
                }

                CategoryEntity category = categoryMap.get(catName.toLowerCase(Locale.ROOT));
                if (category == null) {
                    category = categoryRepository.save(new CategoryEntity(catName, CategoryType.PRODUCT, resolveCategoryIcon(catName)));
                    categoryMap.put(catName.toLowerCase(Locale.ROOT), category);
                }

                ProductEntity saved = saveProduct(
                    name,
                    category,
                    item.path("calories").asDouble(0.0),
                    item.path("protein").asDouble(0.0),
                    item.path("fat").asDouble(0.0),
                    item.path("carbs").asDouble(0.0),
                    item.path("fiber").asDouble(0.0),
                    Math.max(1, item.path("serving").asInt(100)),
                    adminId,
                    barcode
                );
                byName.put(nameKey, saved);
                if (barcode != null) usedBarcodes.add(barcode);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Не удалось загрузить встроенный справочник продуктов", ex);
        }
    }

    private String resolveCategoryIcon(String categoryName) {
        String lower = categoryName.toLowerCase(Locale.ROOT);
        if (lower.contains("хлеб")) return "bakery";
        if (lower.contains("напит")) return "drink";
        if (lower.contains("бобов") || lower.contains("гриб")) return "legumes";
        if (lower.contains("слад") || lower.contains("перекус")) return "sweets";
        if (lower.contains("готов") || lower.contains("блюд")) return "dish";
        return "category";
    }

    private ProductEntity saveProduct(
        String name, CategoryEntity category, double cal, double prot, double fat, double carbs, double fiber, int serving, Long adminId, String barcode
    ) {
        ProductEntity p = new ProductEntity();
        p.setName(name);
        p.setCategory(category);
        p.setCaloriesPer100g(cal);
        p.setProteinPer100g(prot);
        p.setFatPer100g(fat);
        p.setCarbsPer100g(carbs);
        p.setFiberPer100g(fiber);
        p.setDefaultServingG(serving);
        p.setBarcode(barcode);
        p.setVerified(true);
        p.setCreatedByUserId(adminId);
        return productRepository.save(p);
    }

    private record RecipePart(ProductEntity product, double grams) {}

    private RecipeEntity saveRecipe(
        String name, String desc, CategoryEntity category, UserEntity author,
        boolean system, boolean fav, int servings, int timeMin, List<RecipePart> parts
    ) {
        var inputs = parts.stream().map(p -> new NutritionCalculationService.IngredientInput(
            p.product().getCaloriesPer100g(), p.product().getProteinPer100g(),
            p.product().getFatPer100g(), p.product().getCarbsPer100g(),
            p.product().getFiberPer100g(), p.grams()
        )).toList();
        var totals = nutritionService.calculateRecipeTotals(inputs);

        RecipeEntity r = new RecipeEntity();
        r.setName(name);
        r.setDescription(desc);
        r.setCategory(category);
        r.setAuthor(author);
        r.setSystemRecipe(system);
        r.setFavorite(fav);
        r.setServingsCount(servings);
        r.setCookingTimeMin(timeMin);
        r.setTotalWeightG(totals.weightGrams());
        r.setTotalCalories(totals.calories());
        r.setTotalProtein(totals.protein());
        r.setTotalFat(totals.fat());
        r.setTotalCarbs(totals.carbs());
        r.setTotalFiber(totals.fiber());
        for (RecipePart part : parts) {
            r.getIngredients().add(new RecipeIngredientEntity(r, part.product(), part.grams()));
        }
        return recipeRepository.save(r);
    }

    private void saveRecipeDiary(UserEntity user, String dateIso, String time, MealType meal, RecipeEntity r, double grams) {
        double factor = grams / Math.max(1.0, r.getTotalWeightG());
        DiaryEntryEntity e = new DiaryEntryEntity();
        e.setUser(user);
        e.setDateIso(dateIso);
        e.setTimeHhMm(time);
        e.setMealType(meal);
        e.setItemType(DiaryItemType.RECIPE);
        e.setRecipeId(r.getId());
        e.setItemName(r.getName());
        e.setWeightGrams(nutritionService.round1(grams));
        e.setCalories(nutritionService.round1(r.getTotalCalories() * factor));
        e.setProtein(nutritionService.round1(r.getTotalProtein() * factor));
        e.setFat(nutritionService.round1(r.getTotalFat() * factor));
        e.setCarbs(nutritionService.round1(r.getTotalCarbs() * factor));
        e.setFiber(nutritionService.round1(r.getTotalFiber() * factor));
        diaryRepository.save(e);
    }

    private void saveProductDiary(UserEntity user, String dateIso, String time, MealType meal, ProductEntity p, double grams) {
        var calc = nutritionService.calculatePortion(
            p.getCaloriesPer100g(), p.getProteinPer100g(), p.getFatPer100g(),
            p.getCarbsPer100g(), p.getFiberPer100g(), grams
        );
        DiaryEntryEntity e = new DiaryEntryEntity();
        e.setUser(user);
        e.setDateIso(dateIso);
        e.setTimeHhMm(time);
        e.setMealType(meal);
        e.setItemType(DiaryItemType.PRODUCT);
        e.setProductId(p.getId());
        e.setItemName(p.getName());
        e.setWeightGrams(calc.weightGrams());
        e.setCalories(calc.calories());
        e.setProtein(calc.protein());
        e.setFat(calc.fat());
        e.setCarbs(calc.carbs());
        e.setFiber(calc.fiber());
        diaryRepository.save(e);
    }
}
