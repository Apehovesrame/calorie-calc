package ru.zonin.caloriecalc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

/**
 * DTO справочника категорий, продуктов и конструктора рецептов.
 */
public final class CatalogDtos {

    private CatalogDtos() {}

    @Schema(description = "Категория продуктов или рецептов")
    public record CategoryDto(
        @Schema(description = "Идентификатор категории", example = "1")
        Long id,
        @Schema(description = "Название категории", example = "Крупы и злаки")
        String name,
        @Schema(description = "Тип категории (PRODUCT или RECIPE)", example = "PRODUCT")
        String type,
        @Schema(description = "Идентификатор иконки", example = "grain")
        String iconKey
    ) {}

    @Schema(description = "Запрос создания категории")
    public record CreateCategoryRequest(
        @Schema(description = "Название категории", example = "Бобовые")
        @NotBlank(message = "Название категории обязательно")
        @Size(min = 2, max = 100)
        String name,

        @Schema(description = "Тип категории (PRODUCT или RECIPE)", example = "PRODUCT")
        @NotBlank(message = "Тип категории обязателен")
        String type
    ) {}

    @Schema(description = "Продукт / ингредиент справочника (пищевая ценность на 100 г)")
    public record ProductDto(
        @Schema(description = "Идентификатор продукта", example = "1")
        Long id,
        @Schema(description = "Название продукта", example = "Куриное филе (грудка)")
        @NotBlank(message = "Название продукта обязательно")
        @Size(min = 2, max = 120)
        String name,
        @Schema(description = "ID категории", example = "2")
        @NotNull(message = "Категория обязательна")
        Long categoryId,
        @Schema(description = "Название категории (только для чтения в ответах)", accessMode = Schema.AccessMode.READ_ONLY)
        String categoryName,
        @Schema(description = "Калории на 100 г (0–950)", example = "113.0")
        @DecimalMin("0.0") @DecimalMax("950.0")
        double caloriesPer100g,
        @Schema(description = "Белки на 100 г (0–100)", example = "23.6")
        @DecimalMin("0.0") @DecimalMax("100.0")
        double proteinPer100g,
        @Schema(description = "Жиры на 100 г (0–100)", example = "1.9")
        @DecimalMin("0.0") @DecimalMax("100.0")
        double fatPer100g,
        @Schema(description = "Углеводы на 100 г (0–100)", example = "0.4")
        @DecimalMin("0.0") @DecimalMax("100.0")
        double carbsPer100g,
        @Schema(description = "Клетчатка на 100 г (0–100)", example = "0.0")
        @DecimalMin("0.0") @DecimalMax("100.0")
        double fiberPer100g,
        @Schema(description = "Стандартная порция в граммах", example = "150")
        @Min(1) @Max(2000)
        int defaultServingG,
        @Schema(description = "Штрихкод продукта (EAN-13/EAN-8/UPC)", example = "4607025390011")
        @Size(max = 64)
        String barcode
    ) {
        public ProductDto(
            Long id, String name, Long categoryId, String categoryName,
            double caloriesPer100g, double proteinPer100g, double fatPer100g,
            double carbsPer100g, double fiberPer100g, int defaultServingG
        ) {
            this(id, name, categoryId, categoryName, caloriesPer100g, proteinPer100g, fatPer100g, carbsPer100g, fiberPer100g, defaultServingG, null);
        }
    }

    @Schema(description = "Импорт продукта из Open Food Facts / по штрихкоду")
    public record ImportBarcodeProductRequest(
        @Size(max = 64)
        String barcode,
        @NotBlank @Size(min = 2, max = 120)
        String name,
        Long categoryId,
        @DecimalMin("0.0") @DecimalMax("950.0")
        double caloriesPer100g,
        @DecimalMin("0.0") @DecimalMax("100.0")
        double proteinPer100g,
        @DecimalMin("0.0") @DecimalMax("100.0")
        double fatPer100g,
        @DecimalMin("0.0") @DecimalMax("100.0")
        double carbsPer100g,
        @DecimalMin("0.0") @DecimalMax("100.0")
        double fiberPer100g,
        @Min(1) @Max(2000)
        Integer defaultServingG,
        @Size(max = 100)
        String categoryName
    ) {
        public ImportBarcodeProductRequest(
            String barcode, String name, Long categoryId,
            double caloriesPer100g, double proteinPer100g, double fatPer100g,
            double carbsPer100g, double fiberPer100g, Integer defaultServingG
        ) {
            this(barcode, name, categoryId, caloriesPer100g, proteinPer100g, fatPer100g, carbsPer100g, fiberPer100g, defaultServingG, null);
        }
    }

    @Schema(description = "Результат поиска продукта во внешней базе Open Food Facts (на 100 г)")
    public record ExternalFoodItemDto(
        String barcode,
        String name,
        String brand,
        String categoryName,
        double caloriesPer100g,
        double proteinPer100g,
        double fatPer100g,
        double carbsPer100g,
        double fiberPer100g,
        int defaultServingG
    ) {}

    @Schema(description = "Ингредиент в составе рецепта")
    public record RecipeIngredientDto(
        @Schema(description = "ID продукта из справочника", example = "6")
        @NotNull(message = "Укажите продукт")
        Long productId,
        @Schema(description = "Название продукта (заполняется сервером)", accessMode = Schema.AccessMode.READ_ONLY)
        String productName,
        @Schema(description = "Масса ингредиента в граммах", example = "200.0")
        @DecimalMin(value = "1.0", message = "Масса ингредиента должна быть >= 1 г")
        @DecimalMax(value = "5000.0", message = "Масса ингредиента должна быть <= 5000 г")
        double weightGrams
    ) {}

    @Schema(description = "Рецепт блюда с автоматически вычисленной пищевой ценностью")
    public record RecipeDto(
        @Schema(description = "ID рецепта", example = "1")
        Long id,
        @Schema(description = "Название блюда", example = "Куриное филе с рисом и брокколи")
        String name,
        @Schema(description = "Описание приготовления")
        String description,
        @Schema(description = "ID категории рецепта", example = "11")
        Long categoryId,
        @Schema(description = "Название категории", example = "Основные блюда")
        String categoryName,
        @Schema(description = "Имя автора", example = "Михаил Зонин")
        String authorName,
        @Schema(description = "Системный ли рецепт", example = "true")
        boolean isSystem,
        @Schema(description = "В избранном ли", example = "true")
        boolean isFavorite,
        @Schema(description = "Количество порций", example = "2")
        int servingsCount,
        @Schema(description = "Время приготовления (мин)", example = "25")
        int cookingTimeMin,
        @Schema(description = "Общая масса блюда (г)", example = "830.0")
        double totalWeightG,
        @Schema(description = "Суммарная калорийность (ккал)", example = "866.6")
        double totalCalories,
        @Schema(description = "Суммарные белки (г)", example = "85.4")
        double totalProtein,
        @Schema(description = "Суммарные жиры (г)", example = "17.8")
        double totalFat,
        @Schema(description = "Суммарные углеводы (г)", example = "93.1")
        double totalCarbs,
        @Schema(description = "Суммарная клетчатка (г)", example = "6.8")
        double totalFiber,
        @Schema(description = "Калорийность 1 порции (ккал)", example = "433.3")
        double caloriesPerServing,
        @Schema(description = "Калорийность на 100 г (ккал)", example = "104.4")
        double caloriesPer100g,
        @Schema(description = "Список ингредиентов с граммовками")
        List<RecipeIngredientDto> ingredients
    ) {}

    @Schema(description = "Запрос создания или обновления блюда в конструкторе рецептов")
    public record CreateOrUpdateRecipeRequest(
        @Schema(description = "Название блюда", example = "Боул с курицей и киноа")
        @NotBlank(message = "Название блюда обязательно")
        @Size(min = 2, max = 140)
        String name,

        @Schema(description = "Описание приготовления", example = "Смешать отварную киноа с запечённой грудкой и овощами")
        @Size(max = 1500)
        String description,

        @Schema(description = "ID категории рецепта", example = "11")
        @NotNull(message = "Категория обязательна")
        Long categoryId,

        @Schema(description = "Количество порций (1–30)", example = "2")
        @Min(1) @Max(30)
        int servingsCount,

        @Schema(description = "Время приготовления в минутах (1–300)", example = "20")
        @Min(1) @Max(300)
        int cookingTimeMin,

        @Schema(description = "Ингредиенты рецепта (минимум 1)")
        @NotEmpty(message = "Добавьте хотя бы один ингредиент")
        List<@Valid RecipeIngredientDto> ingredients
    ) {}
}
