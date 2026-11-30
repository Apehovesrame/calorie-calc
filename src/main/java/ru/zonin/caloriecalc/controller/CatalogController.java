package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.domain.enums.CategoryType;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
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

    @GetMapping("/products/barcode/{barcode}")
    @Operation(summary = "Поиск продукта по штрихкоду")
    public ResponseEntity<CatalogDtos.ProductDto> getProductByBarcode(
        @Parameter(description = "Штрихкод (EAN-13 / UPC)", example = "4607025390011") @PathVariable String barcode
    ) {
        return ResponseEntity.ok(catalogService.getProductByBarcode(barcode));
    }

    @PostMapping("/products/import-barcode")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Сохранить продукт, найденный по штрихкоду (Open Food Facts)")
    public ResponseEntity<CatalogDtos.ProductDto> importProductByBarcode(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody CatalogDtos.ImportBarcodeProductRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(catalogService.importProductByBarcode(principal.userId(), request));
    }
}
