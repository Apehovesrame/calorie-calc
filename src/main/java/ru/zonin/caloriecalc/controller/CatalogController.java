package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.domain.enums.CategoryType;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.service.CatalogAndRecipeService;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "3. Справочник продуктов и категорий", description = "Поиск продуктов и фильтрация по категориям")
public class CatalogController {

    private final CatalogAndRecipeService catalogService;

    public CatalogController(CatalogAndRecipeService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/categories")
    @Operation(summary = "Список категорий", description = "Возвращает категории продуктов или рецептов (опционально с фильтром по типу).")
    @ApiResponse(responseCode = "200", description = "Список категорий")
    public ResponseEntity<List<CatalogDtos.CategoryDto>> getCategories(
        @Parameter(description = "Фильтр типа категории (PRODUCT / RECIPE)") @RequestParam(required = false) CategoryType type
    ) {
        return ResponseEntity.ok(catalogService.getCategories(type));
    }

    @GetMapping("/products")
    @Operation(summary = "Поиск и фильтрация продуктов", description = "Возвращает список продуктов из PostgreSQL с фильтрацией по categoryId и подстроке query.")
    public ResponseEntity<List<CatalogDtos.ProductDto>> getProducts(
        @Parameter(description = "ID категории продуктов") @RequestParam(required = false) Long categoryId,
        @Parameter(description = "Поисковый запрос по названию", example = "Куриное") @RequestParam(required = false) String query
    ) {
        return ResponseEntity.ok(catalogService.searchProducts(categoryId, query));
    }

    @GetMapping("/products/{id}")
    @Operation(summary = "Получить карточку продукта по ID")
    public ResponseEntity<CatalogDtos.ProductDto> getProduct(
        @Parameter(description = "ID продукта", example = "1") @PathVariable Long id
    ) {
        return ResponseEntity.ok(catalogService.getProduct(id));
    }
}
