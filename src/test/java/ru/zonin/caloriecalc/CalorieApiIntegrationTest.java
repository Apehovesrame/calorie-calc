package ru.zonin.caloriecalc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Интеграционные тесты REST API, JWT-безопасности, ролевой модели, Swagger/SpringDoc и генерации Excel/PDF.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CalorieApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = """
            {"email":"%s","password":"%s"}
            """.formatted(email, password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void openApiDocumentationIsExposedAndContainsAnnotatedGroups() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("CalorieCalc REST API")))
            .andExpect(content().string(containsString("bearerAuth")))
            .andExpect(content().string(containsString("/api/reports/export")));

        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/index.html"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("CalorieCalc Web")))
            .andExpect(content().string(containsString("togglePasswordBtn")));

        mockMvc.perform(get("/css/styles.css")).andExpect(status().isOk());
        mockMvc.perform(get("/js/app.js")).andExpect(status().isOk());
    }

    @Test
    void recipeBuilderDiaryAndBmiEndpointsWorkEndToEnd() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");

        // Расчёт ИМТ, обновление профиля и получение рецептов/дневника/замеров
        mockMvc.perform(get("/api/recipes")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/profile/me")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "fullName": "Максим",
                      "gender": "MALE",
                      "birthDateIso": "2003-02-05",
                      "heightCm": 180,
                      "weightKg": 70.0,
                      "targetWeightKg": 60.0,
                      "goal": "LOSE_WEIGHT",
                      "activityLevel": "SEDENTARY",
                      "recalculateTargets": true
                    }
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/profile/bmi")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.categoryTitle").value("Нормальная масса тела"));

        // Создание рецепта через конструктор (продукт ID=1, 200 г)
        MvcResult recipeResult = mockMvc.perform(post("/api/recipes")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Овсянка на воде",
                      "description": "Быстрый завтрак",
                      "categoryId": 8,
                      "servingsCount": 1,
                      "cookingTimeMin": 7,
                      "ingredients": [
                        {"productId": 1, "weightGrams": 100.0}
                      ]
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.totalCalories").value(352.0))
            .andReturn();

        Long recipeId = objectMapper.readTree(recipeResult.getResponse().getContentAsString()).get("id").asLong();
        String today = LocalDate.now().toString();

        // Добавление рецепта в дневник питания и добавление воды
        mockMvc.perform(post("/api/diary")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "dateIso": "%s",
                      "timeHhMm": "09:15",
                      "mealType": "BREAKFAST",
                      "itemType": "RECIPE",
                      "recipeId": %d,
                      "weightGrams": 100.0
                    }
                    """.formatted(today, recipeId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.calories").value(352.0));

        MvcResult waterResult = mockMvc.perform(post("/api/tracking/water")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","amountMl":300}
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.amountMl").value(300))
            .andReturn();

        Long waterId = objectMapper.readTree(waterResult.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(delete("/api/tracking/water/{id}", waterId)
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());

        MvcResult measResult = mockMvc.perform(post("/api/tracking/measurements")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","weightKg":78.1,"waistCm":81.0}
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.weightKg").value(78.1))
            .andReturn();

        Long measId = objectMapper.readTree(measResult.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(delete("/api/tracking/measurements/{id}", measId)
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());
    }

    @Test
    void roleAccessControlBlocksUserFromAdminAndAllowsAdminProductCreation() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");
        String adminToken = loginAndGetToken("admin@caloriecalc.ru", "Admin123");

        // Обычный пользователь получает 403 Forbidden на админском маршруте
        mockMvc.perform(get("/api/admin/users")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isForbidden());

        // Администратор получает список пользователей и может добавить продукт
        mockMvc.perform(get("/api/admin/users")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("m.zonin@mail.ru")));

        String newProductJson = """
            {
              "name": "Сыр Сулугуни",
              "categoryId": 4,
              "caloriesPer100g": 290.0,
              "proteinPer100g": 20.5,
              "fatPer100g": 22.0,
              "carbsPer100g": 0.5,
              "fiberPer100g": 0.0,
              "defaultServingG": 40
            }
            """;

        mockMvc.perform(post("/api/admin/products")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(newProductJson))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Сыр Сулугуни"));
    }

    @Test
    void serverValidationRejectsInvalidFormatAndInvalidBusinessMacroPercent() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");

        // Некорректный формат email при регистрации -> 400
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"bad-email","password":"User123","fullName":"Иван"}
                    """))
            .andExpect(status().isBadRequest());

        // Бизнес-ошибка: сумма Б+Ж+У = 90% != 100% -> 422
        mockMvc.perform(put("/api/profile/targets")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dailyCaloriesTarget":2200,"proteinPct":30,"fatPct":30,"carbsPct":30,"waterTargetMl":2200}
                    """))
            .andExpect(status().isUnprocessableContent());
    }

    @Test
    void exportsValidExcelAndPdfReportsAndSendsEmailDigest() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");
        String today = LocalDate.now().toString();
        String weekAgo = LocalDate.now().minusDays(7).toString();

        MvcResult xlsxResult = mockMvc.perform(get("/api/reports/export")
                .header("Authorization", "Bearer " + userToken)
                .param("from", weekAgo)
                .param("to", today)
                .param("format", "xlsx"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("spreadsheetml.sheet")))
            .andReturn();

        byte[] xlsxBytes = xlsxResult.getResponse().getContentAsByteArray();
        assertTrue(xlsxBytes.length > 100);
        // XLSX — это ZIP-архив, начинается с 'P' 'K'
        assertEquals('P', (char) xlsxBytes[0]);
        assertEquals('K', (char) xlsxBytes[1]);

        MvcResult pdfResult = mockMvc.perform(get("/api/reports/export")
                .header("Authorization", "Bearer " + userToken)
                .param("from", weekAgo)
                .param("to", today)
                .param("format", "pdf"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("application/pdf")))
            .andReturn();

        byte[] pdfBytes = pdfResult.getResponse().getContentAsByteArray();
        assertTrue(pdfBytes.length > 100);
        assertEquals("%PDF-", new String(pdfBytes, 0, 5));

        mockMvc.perform(post("/api/notifications/send-digest")
                .header("Authorization", "Bearer " + userToken)
                .param("date", today))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recipientEmail").value("m.zonin@mail.ru"));
    }

    @Test
    void waterSetEndpointMeasurementInheritanceAndNotificationPreferencesWork() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");
        String today = LocalDate.now().toString();

        // 1. Установка точного объёма воды и обнуление через PUT /api/tracking/water
        mockMvc.perform(put("/api/tracking/water")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","amountMl":750}
                    """.formatted(today)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].amountMl").value(750));

        mockMvc.perform(put("/api/tracking/water")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","amountMl":0}
                    """.formatted(today)))
            .andExpect(status().isOk())
            .andExpect(content().string("[]"));

        // 2. Сохранение полного замера, затем только веса -> ранее сохранённые обхваты наследуются
        MvcResult firstMeas = mockMvc.perform(post("/api/tracking/measurements")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","weightKg":72.0,"chestCm":98.0,"waistCm":88.0}
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andReturn();
        Long m1Id = objectMapper.readTree(firstMeas.getResponse().getContentAsString()).get("id").asLong();

        MvcResult secondMeas = mockMvc.perform(post("/api/tracking/measurements")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","weightKg":71.0}
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.weightKg").value(71.0))
            .andExpect(jsonPath("$.chestCm").value(98.0))
            .andExpect(jsonPath("$.waistCm").value(88.0))
            .andReturn();
        Long m2Id = objectMapper.readTree(secondMeas.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/tracking/measurements/{id}", m2Id).header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tracking/measurements/{id}", m1Id).header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());

        // 3. Сохранение и чтение настроек уведомлений
        mockMvc.perform(put("/api/notifications/preferences")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "breakfastEnabled": true,
                      "breakfastTime": "08:00",
                      "snackEnabled": true,
                      "snackTime": "10:00",
                      "lunchEnabled": true,
                      "lunchTime": "12:00",
                      "dinnerEnabled": true,
                      "dinnerTime": "18:00",
                      "waterEnabled": true,
                      "waterTimes": ["12:00", "15:00"],
                      "activityEnabled": true,
                      "activityTime": "19:00",
                      "weighInEnabled": true,
                      "weighInDayOfWeek": 1,
                      "weighInTime": "07:30",
                      "emailDigestEnabled": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.snackEnabled").value(true))
            .andExpect(jsonPath("$.waterTimes[1]").value("15:00"))
            .andExpect(jsonPath("$.activityEnabled").value(true));

        mockMvc.perform(get("/api/notifications/preferences")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.weighInDayOfWeek").value(1))
            .andExpect(jsonPath("$.weighInTime").value("07:30"));

        // 4. Проверка расчёта ККБЖУ и ИМТ для FEMALE / 2003-02-05 / 160 см / 50 кг / цель 40 кг / MAINTAIN / SEDENTARY
        mockMvc.perform(put("/api/profile/me")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "fullName": "Максим Зонин",
                      "gender": "FEMALE",
                      "birthDateIso": "2003-02-05",
                      "heightCm": 160,
                      "weightKg": 50.0,
                      "targetWeightKg": 40.0,
                      "goal": "MAINTAIN",
                      "activityLevel": "SEDENTARY",
                      "recalculateTargets": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.dailyCaloriesTarget").value(1469))
            .andExpect(jsonPath("$.proteinTargetG").value(99))
            .andExpect(jsonPath("$.fatTargetG").value(46))
            .andExpect(jsonPath("$.carbsTargetG").value(165))
            .andExpect(jsonPath("$.waterTargetMl").value(1500));

        mockMvc.perform(get("/api/profile/bmi")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bmi").value(19.5))
            .andExpect(jsonPath("$.categoryTitle").value("Нормальная масса тела"));
    }

    @Test
    void quickCaloriesCopyMealsActivitiesNotesAndInsightsWorkEndToEnd() throws Exception {
        String userToken = loginAndGetToken("m.zonin@mail.ru", "User123");
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();
        String tomorrow = LocalDate.now().plusDays(1).toString();

        // 1. Быстрые калории (QUICK) с белками и клетчаткой
        MvcResult quickRes = mockMvc.perform(post("/api/diary")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "dateIso": "%s",
                      "mealType": "DINNER",
                      "itemType": "QUICK",
                      "itemName": "Ужин в кафе",
                      "calories": 520.0,
                      "protein": 28.0,
                      "fat": 18.0,
                      "carbs": 55.0,
                      "fiber": 6.5
                    }
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.itemType").value("QUICK"))
            .andExpect(jsonPath("$.itemName").value("Ужин в кафе"))
            .andExpect(jsonPath("$.calories").value(520.0))
            .andExpect(jsonPath("$.fiber").value(6.5))
            .andReturn();
        Long quickId = objectMapper.readTree(quickRes.getResponse().getContentAsString()).get("id").asLong();

        // 2. Копирование приёма пищи со вчера (BREAKFAST) на завтра + перенос/копирование конкретной записи на другой приём и несколько дат
        MvcResult copyRes = mockMvc.perform(post("/api/diary/copy")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"sourceDateIso":"%s","targetDateIso":"%s","mealType":"BREAKFAST"}
                    """.formatted(yesterday, tomorrow)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$[0].dateIso").value(tomorrow))
            .andExpect(jsonPath("$[0].mealType").value("BREAKFAST"))
            .andReturn();
        JsonNode copiedArr = objectMapper.readTree(copyRes.getResponse().getContentAsString());
        assertTrue(copiedArr.size() >= 1);
        for (JsonNode n : copiedArr) {
            mockMvc.perform(delete("/api/diary/{id}", n.get("id").asLong())
                    .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNoContent());
        }

        String dayAfterTomorrow = LocalDate.now().plusDays(2).toString();
        MvcResult multiCopyRes = mockMvc.perform(post("/api/diary/copy")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"sourceDateIso":"%s","targetDateIsos":["%s","%s"],"targetMealType":"SNACK","entryId":%d}
                    """.formatted(today, tomorrow, dayAfterTomorrow, quickId)))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode multiArr = objectMapper.readTree(multiCopyRes.getResponse().getContentAsString());
        assertEquals(2, multiArr.size());
        for (JsonNode n : multiArr) {
            assertEquals("SNACK", n.get("mealType").asText());
            mockMvc.perform(delete("/api/diary/{id}", n.get("id").asLong())
                    .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNoContent());
        }

        // 3. Тренировка / активность (расчёт сожжённых ккал) + удаление
        MvcResult actRes = mockMvc.perform(post("/api/tracking/activities")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","activityType":"RUNNING","title":"Пробежка в парке","durationMin":30}
                    """.formatted(today)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value("Пробежка в парке"))
            .andExpect(jsonPath("$.caloriesBurned").isNumber())
            .andReturn();
        Long actId = objectMapper.readTree(actRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/tracking/activities")
                .header("Authorization", "Bearer " + userToken)
                .param("date", today))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Пробежка в парке")));

        // 4. Заметка и самочувствие за день
        mockMvc.perform(put("/api/tracking/notes")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dateIso":"%s","sleepHours":8.0,"energyLevel":5,"mood":"GREAT","noteText":"Бодрый день!"}
                    """.formatted(today)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mood").value("GREAT"))
            .andExpect(jsonPath("$.energyLevel").value(5));

        // 5. Инсайты: стрик, оценка 0-100, клетчатка, сожжённые ккал и прогноз
        mockMvc.perform(get("/api/diary/insights")
                .header("Authorization", "Bearer " + userToken)
                .param("date", today))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.streakDays").isNumber())
            .andExpect(jsonPath("$.score").isNumber())
            .andExpect(jsonPath("$.fiberTargetG").value(30))
            .andExpect(jsonPath("$.burnedCalories").isNumber())
            .andExpect(jsonPath("$.forecastSummary").isNotEmpty());

        mockMvc.perform(delete("/api/tracking/activities/{id}", actId)
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/diary/{id}", quickId)
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isNoContent());

        // 6. Штрихкод продукта (поиск сидированного и импорт нового) + таймер голодания
        mockMvc.perform(get("/api/products/barcode/4607025390011")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Овсяные хлопья Геркулес"));

        mockMvc.perform(post("/api/products/import-barcode")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"barcode":"4600000099999","name":"Батончик протеиновый тест","categoryName":"Сладости и перекусы","caloriesPer100g":360,"proteinPer100g":30,"fatPer100g":12,"carbsPer100g":32,"fiberPer100g":5,"defaultServingG":60}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.barcode").value("4600000099999"))
            .andExpect(jsonPath("$.categoryName").value("Сладости и перекусы"));

        // Проверка расширенного каталога продуктов с КБЖУ и штрихкодами
        MvcResult prodListRes = mockMvc.perform(get("/api/products")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode prodArr = objectMapper.readTree(prodListRes.getResponse().getContentAsString());
        assertTrue(prodArr.size() >= 150, "Расширенный каталог должен содержать >= 150 продуктов, найдено: " + prodArr.size());

        mockMvc.perform(get("/api/products/barcode/4607053473780")
                .header("Authorization", "Bearer " + userToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value(containsString("Кефир")));

        mockMvc.perform(put("/api/tracking/fasting")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"protocol":"16:8","fastingHours":16,"eatingHours":8,"active":true,"startedAtEpochMs":1700000000000}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.protocol").value("16:8"));
    }

    @Test
    void openFoodFactsJsonParserExtractsRussianProductAndCategory() {
        String sampleSearchJson = """
            {
              "products": [
                {
                  "code": "4607053473780",
                  "product_name_ru": "Кефир 2,5%",
                  "brands": "Простоквашино",
                  "categories_tags": ["en:dairies", "ru:kefir"],
                  "nutriments": {
                    "energy-kcal_100g": 50,
                    "proteins_100g": 2.8,
                    "fat_100g": 2.5,
                    "carbohydrates_100g": 4.0
                  },
                  "serving_quantity": 250
                },
                {
                  "code": "0000000000000",
                  "product_name": "Пустой товар без КБЖУ",
                  "nutriments": {}
                }
              ]
            }
            """;
        var parsed = ru.zonin.caloriecalc.service.OpenFoodFactsService.parseSearchJson(sampleSearchJson);
        assertEquals(1, parsed.size());
        var item = parsed.get(0);
        assertEquals("4607053473780", item.barcode());
        assertEquals("Кефир 2,5% (Простоквашино)", item.name());
        assertEquals("Молочные и яйца", item.categoryName());
        assertEquals(50.0, item.caloriesPer100g());
        assertEquals(250, item.defaultServingG());

        String sampleHitsJson = """
            {
              "hits": [
                {
                  "code": "4640106724316",
                  "product_name": "Пельмени &quot;Домашние&quot;",
                  "brands": ["xx:мираторг"],
                  "nutriments": {
                    "energy-kcal_100g": 320,
                    "proteins_100g": 10,
                    "fat_100g": 18,
                    "carbohydrates_100g": 29
                  }
                }
              ]
            }
            """;
        var parsedHits = ru.zonin.caloriecalc.service.OpenFoodFactsService.parseSearchJson(sampleHitsJson);
        assertEquals(1, parsedHits.size());
        assertEquals("Пельмени \"Домашние\" (Мираторг)", parsedHits.get(0).name());
        assertEquals("Готовые блюда", parsedHits.get(0).categoryName());
        assertEquals("4640106724316", parsedHits.get(0).barcode());
    }
}
