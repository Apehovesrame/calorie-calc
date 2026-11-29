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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.dto.ProfileDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.AuthAndProfileService;
import ru.zonin.caloriecalc.service.CatalogAndRecipeService;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "8. Кабинет администратора (ADMIN)", description = "Управление пользователями, ролями и справочником ингредиентов/категорий")
public class AdminController {

    private final AuthAndProfileService profileService;
    private final CatalogAndRecipeService catalogService;

    public AdminController(AuthAndProfileService profileService, CatalogAndRecipeService catalogService) {
        this.profileService = profileService;
        this.catalogService = catalogService;
    }

    @GetMapping("/users")
    @Operation(summary = "Список всех пользователей системы")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Список пользователей"),
        @ApiResponse(responseCode = "403", description = "Требуется роль ADMIN")
    })
    public ResponseEntity<List<ProfileDtos.UserProfileDto>> getAllUsers() {
        return ResponseEntity.ok(profileService.getAllUsers());
    }

    @PutMapping("/users/{id}")
    @Operation(summary = "Изменить роль и статус активности пользователя")
    public ResponseEntity<ProfileDtos.UserProfileDto> updateUserRoleAndStatus(
        @AuthenticationPrincipal AuthenticatedUserPrincipal admin,
        @Parameter(description = "ID пользователя", example = "1") @PathVariable Long id,
        @Valid @RequestBody ProfileDtos.AdminUserUpdateRequest request
    ) {
        return ResponseEntity.ok(profileService.updateUserRoleAndStatus(admin.userId(), id, request));
    }

    @DeleteMapping("/users/{id}")
    @Operation(summary = "Удалить пользователя по ID")
    public ResponseEntity<Void> deleteUser(
        @AuthenticationPrincipal AuthenticatedUserPrincipal admin,
        @PathVariable Long id
    ) {
        profileService.deleteUserByAdmin(admin.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/categories")
    @Operation(summary = "Добавить категорию продуктов или рецептов")
    public ResponseEntity<CatalogDtos.CategoryDto> createCategory(
        @Valid @RequestBody CatalogDtos.CreateCategoryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createCategory(request));
    }

    @PostMapping("/products")
    @Operation(summary = "Добавить продукт в справочник ингредиентов")
    public ResponseEntity<CatalogDtos.ProductDto> createProduct(
        @AuthenticationPrincipal AuthenticatedUserPrincipal admin,
        @Valid @RequestBody CatalogDtos.ProductDto product
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createProduct(admin.userId(), product));
    }

    @PutMapping("/products/{id}")
    @Operation(summary = "Редактировать продукт в справочнике")
    public ResponseEntity<CatalogDtos.ProductDto> updateProduct(
        @PathVariable Long id,
        @Valid @RequestBody CatalogDtos.ProductDto product
    ) {
        return ResponseEntity.ok(catalogService.updateProduct(id, product));
    }

    @DeleteMapping("/products/{id}")
    @Operation(summary = "Удалить продукт из справочника")
    public ResponseEntity<Void> deleteProduct(@PathVariable Long id) {
        catalogService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
}
