package ru.zonin.caloriecalc.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.zonin.caloriecalc.domain.entity.CategoryEntity;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.enums.CategoryType;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.exception.ForbiddenOperationException;
import ru.zonin.caloriecalc.repository.CategoryRepository;
import ru.zonin.caloriecalc.repository.ProductRepository;
import ru.zonin.caloriecalc.repository.RecipeRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Модульные тесты конструктора рецептов и прав редактирования с использованием Mockito.
 */
@ExtendWith(MockitoExtension.class)
class CatalogAndRecipeServiceTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private ProductRepository productRepository;
    @Mock private RecipeRepository recipeRepository;
    @Mock private AuthAndProfileService authAndProfileService;
    @Spy private NutritionCalculationService nutritionService = new NutritionCalculationService();

    @InjectMocks
    private CatalogAndRecipeService catalogService;

    @Test
    void createRecipeComputesTotalNutritionAndPerServing() {
        UserEntity author = new UserEntity();
        author.setId(1L);
        author.setFullName("Михаил Зонин");

        CategoryEntity recipeCat = new CategoryEntity("Основные блюда", CategoryType.RECIPE, "main");
        recipeCat.setId(10L);

        ProductEntity chicken = new ProductEntity();
        chicken.setId(1L);
        chicken.setName("Куриное филе");
        chicken.setCaloriesPer100g(113.0);
        chicken.setProteinPer100g(23.6);
        chicken.setFatPer100g(1.9);
        chicken.setCarbsPer100g(0.4);

        when(authAndProfileService.findUser(1L)).thenReturn(author);
        when(categoryRepository.findById(10L)).thenReturn(Optional.of(recipeCat));
        when(productRepository.findById(1L)).thenReturn(Optional.of(chicken));
        when(recipeRepository.save(any(RecipeEntity.class))).thenAnswer(inv -> {
            RecipeEntity r = inv.getArgument(0);
            r.setId(99L);
            return r;
        });

        var req = new CatalogDtos.CreateOrUpdateRecipeRequest(
            "Курица гриль",
            "Запечь в духовке",
            10L,
            2,
            25,
            List.of(new CatalogDtos.RecipeIngredientDto(1L, null, 300.0))
        );

        CatalogDtos.RecipeDto created = catalogService.createRecipe(1L, false, req);
        assertEquals(99L, created.id());
        assertEquals(300.0, created.totalWeightG(), 0.1);
        assertEquals(339.0, created.totalCalories(), 0.1);
        assertEquals(169.5, created.caloriesPerServing(), 0.1);
        assertEquals(113.0, created.caloriesPer100g(), 0.1);
    }

    @Test
    void createRecipeRejectsProductCategoryType() {
        UserEntity author = new UserEntity();
        author.setId(1L);
        CategoryEntity wrongCat = new CategoryEntity("Овощи", CategoryType.PRODUCT, "veg");
        wrongCat.setId(5L);

        when(authAndProfileService.findUser(1L)).thenReturn(author);
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(wrongCat));

        var req = new CatalogDtos.CreateOrUpdateRecipeRequest(
            "Тест", "Описание", 5L, 1, 10,
            List.of(new CatalogDtos.RecipeIngredientDto(1L, null, 100.0))
        );

        assertThrows(BusinessValidationException.class, () -> catalogService.createRecipe(1L, false, req));
    }

    @Test
    void updateRecipeRejectsNonAuthorRegularUser() {
        UserEntity owner = new UserEntity();
        owner.setId(1L);
        RecipeEntity existing = new RecipeEntity();
        existing.setId(50L);
        existing.setAuthor(owner);

        when(recipeRepository.findById(50L)).thenReturn(Optional.of(existing));

        var req = new CatalogDtos.CreateOrUpdateRecipeRequest(
            "Чужой рецепт", "", 10L, 1, 10,
            List.of(new CatalogDtos.RecipeIngredientDto(1L, null, 100.0))
        );

        assertThrows(ForbiddenOperationException.class, () -> catalogService.updateRecipe(2L, false, 50L, req));
    }
}
