package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.domain.enums.UserRole;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.CatalogAndRecipeService;

import java.util.List;

@RestController
@RequestMapping("/api/recipes")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "4. Конструктор рецептов", description = "Создание, расчёт КБЖУ, редактирование и личная коллекция рецептов")
public class RecipeController {

    private final CatalogAndRecipeService catalogService;

    public RecipeController(CatalogAndRecipeService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(summary = "Список доступных рецептов", description = "Возвращает системные и собственные рецепты пользователя с фильтрами.")
    public ResponseEntity<List<CatalogDtos.RecipeDto>> getRecipes(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "ID категории рецептов") @RequestParam(required = false) Long categoryId,
        @Parameter(description = "Только избранные") @RequestParam(defaultValue = "false") boolean onlyFavorites,
        @Parameter(description = "Только мои рецепты") @RequestParam(defaultValue = "false") boolean onlyMine,
        @Parameter(description = "Поиск по названию") @RequestParam(required = false) String query
    ) {
        boolean isAdmin = principal.role() == UserRole.ADMIN;
        return ResponseEntity.ok(
            catalogService.searchRecipes(principal.userId(), isAdmin, categoryId, onlyFavorites, onlyMine, query)
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Детали рецепта по ID")
    public ResponseEntity<CatalogDtos.RecipeDto> getRecipe(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(catalogService.getRecipe(principal.userId(), principal.role() == UserRole.ADMIN, id));
    }

    @PostMapping
    @Operation(summary = "Создать блюдо через конструктор рецептов", description = "Автоматически рассчитывает суммарную калорийность, КБЖУ, вес блюда и показатели на 100 г / порцию.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Рецепт создан и сохранён в коллекцию"),
        @ApiResponse(responseCode = "400", description = "Некорректный формат данных"),
        @ApiResponse(responseCode = "404", description = "Один из ингредиентов или категория не найдены")
    })
    public ResponseEntity<CatalogDtos.RecipeDto> createRecipe(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody CatalogDtos.CreateOrUpdateRecipeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(catalogService.createRecipe(principal.userId(), principal.role() == UserRole.ADMIN, request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Редактировать собственный рецепт с пересчётом КБЖУ")
    public ResponseEntity<CatalogDtos.RecipeDto> updateRecipe(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id,
        @Valid @RequestBody CatalogDtos.CreateOrUpdateRecipeRequest request
    ) {
        return ResponseEntity.ok(
            catalogService.updateRecipe(principal.userId(), principal.role() == UserRole.ADMIN, id, request)
        );
    }

    @PatchMapping("/{id}/favorite")
    @Operation(summary = "Добавить или убрать рецепт из избранного")
    public ResponseEntity<CatalogDtos.RecipeDto> toggleFavorite(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            catalogService.toggleFavorite(principal.userId(), principal.role() == UserRole.ADMIN, id)
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Удалить рецепт")
    public ResponseEntity<Void> deleteRecipe(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id
    ) {
        catalogService.deleteRecipe(principal.userId(), principal.role() == UserRole.ADMIN, id);
        return ResponseEntity.noContent().build();
    }
}
