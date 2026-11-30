package ru.zonin.caloriecalc.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.zonin.caloriecalc.domain.entity.CategoryEntity;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;
import ru.zonin.caloriecalc.domain.entity.RecipeIngredientEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.enums.CategoryType;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.exception.ForbiddenOperationException;
import ru.zonin.caloriecalc.exception.ResourceNotFoundException;
import ru.zonin.caloriecalc.repository.CategoryRepository;
import ru.zonin.caloriecalc.repository.ProductRepository;
import ru.zonin.caloriecalc.repository.RecipeRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * Сервис справочника категорий, продуктов и конструктора рецептов с авторасчётом КБЖУ.
 */
@Service
public class CatalogAndRecipeService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final RecipeRepository recipeRepository;
    private final AuthAndProfileService authAndProfileService;
    private final NutritionCalculationService nutritionService;

    public CatalogAndRecipeService(
        CategoryRepository categoryRepository,
        ProductRepository productRepository,
        RecipeRepository recipeRepository,
        AuthAndProfileService authAndProfileService,
        NutritionCalculationService nutritionService
    ) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.recipeRepository = recipeRepository;
        this.authAndProfileService = authAndProfileService;
        this.nutritionService = nutritionService;
    }

    // --- Категории ---

    @Transactional(readOnly = true)
    public List<CatalogDtos.CategoryDto> getCategories(CategoryType type) {
        List<CategoryEntity> list = (type == null)
            ? categoryRepository.findAll()
            : categoryRepository.findAllByTypeOrderByNameAsc(type);
        return list.stream().map(c -> new CatalogDtos.CategoryDto(c.getId(), c.getName(), c.getType().name(), c.getIconKey())).toList();
    }

    @Transactional
    public CatalogDtos.CategoryDto createCategory(CatalogDtos.CreateCategoryRequest req) {
        CategoryType type;
        try {
            type = CategoryType.valueOf(req.type().trim().toUpperCase());
        } catch (Exception ex) {
            throw new BusinessValidationException("Тип категории должен быть PRODUCT или RECIPE");
        }
        CategoryEntity saved = categoryRepository.save(new CategoryEntity(req.name().trim(), type, "category"));
        return new CatalogDtos.CategoryDto(saved.getId(), saved.getName(), saved.getType().name(), saved.getIconKey());
    }

    // --- Продукты ---

    @Transactional(readOnly = true)
    public List<CatalogDtos.ProductDto> searchProducts(Long categoryId, String query) {
        return productRepository.searchProducts(categoryId, query == null ? "" : query.trim())
            .stream().map(this::toProductDto).toList();
    }

    @Transactional(readOnly = true)
    public CatalogDtos.ProductDto getProduct(Long id) {
        return toProductDto(findProduct(id));
    }

    @Transactional(readOnly = true)
    public CatalogDtos.ProductDto getProductByBarcode(String barcode) {
        String clean = barcode == null ? "" : barcode.trim();
        if (clean.isEmpty()) {
            throw new BusinessValidationException("Укажите штрихкод продукта");
        }
        return productRepository.findFirstByBarcode(clean)
            .map(this::toProductDto)
            .orElseThrow(() -> new ResourceNotFoundException("Продукт со штрихкодом " + clean + " не найден в базе"));
    }

    @Transactional
    public CatalogDtos.ProductDto importProductByBarcode(Long userId, CatalogDtos.ImportBarcodeProductRequest req) {
        String cleanBarcode = req.barcode() == null ? "" : req.barcode().trim();
        if (!cleanBarcode.isEmpty()) {
            var existingByBarcode = productRepository.findFirstByBarcode(cleanBarcode);
            if (existingByBarcode.isPresent()) {
                return toProductDto(existingByBarcode.get());
            }
        }
        String cleanName = req.name().trim();
        var existingByName = productRepository.findFirstByNameIgnoreCase(cleanName);
        if (existingByName.isPresent()) {
            ProductEntity entity = existingByName.get();
            if (!cleanBarcode.isEmpty() && (entity.getBarcode() == null || entity.getBarcode().isBlank())) {
                entity.setBarcode(cleanBarcode);
                entity = productRepository.save(entity);
            }
            return toProductDto(entity);
        }

        CategoryEntity category = resolveProductCategory(req.categoryId(), req.categoryName());

        ProductEntity entity = new ProductEntity();
        entity.setName(cleanName);
        entity.setCategory(category);
        entity.setCaloriesPer100g(nutritionService.round1(req.caloriesPer100g()));
        entity.setProteinPer100g(nutritionService.round1(req.proteinPer100g()));
        entity.setFatPer100g(nutritionService.round1(req.fatPer100g()));
        entity.setCarbsPer100g(nutritionService.round1(req.carbsPer100g()));
        entity.setFiberPer100g(nutritionService.round1(req.fiberPer100g()));
        entity.setDefaultServingG(req.defaultServingG() != null ? req.defaultServingG() : 100);
        entity.setBarcode(cleanBarcode.isEmpty() ? null : cleanBarcode);
        entity.setVerified(false);
        entity.setCreatedByUserId(userId);
        return toProductDto(productRepository.save(entity));
    }

    private CategoryEntity resolveProductCategory(Long categoryId, String categoryName) {
        if (categoryId != null) {
            return findCategory(categoryId, CategoryType.PRODUCT);
        }
        List<CategoryEntity> allProductCats = categoryRepository.findAllByTypeOrderByNameAsc(CategoryType.PRODUCT);
        if (categoryName != null && !categoryName.isBlank()) {
            String target = categoryName.trim();
            for (CategoryEntity cat : allProductCats) {
                if (cat.getName().equalsIgnoreCase(target)) {
                    return cat;
                }
            }
        }
        return allProductCats.stream().findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Категории продуктов не найдены"));
    }

    @Transactional
    public CatalogDtos.ProductDto createProduct(Long adminUserId, CatalogDtos.ProductDto dto) {
        CategoryEntity cat = findCategory(dto.categoryId(), CategoryType.PRODUCT);
        ProductEntity entity = new ProductEntity();
        applyProductFields(entity, dto, cat);
        entity.setCreatedByUserId(adminUserId);
        entity.setVerified(true);
        return toProductDto(productRepository.save(entity));
    }

    @Transactional
    public CatalogDtos.ProductDto updateProduct(Long productId, CatalogDtos.ProductDto dto) {
        ProductEntity entity = findProduct(productId);
        CategoryEntity cat = findCategory(dto.categoryId(), CategoryType.PRODUCT);
        applyProductFields(entity, dto, cat);
        return toProductDto(productRepository.save(entity));
    }

    @Transactional
    public void deleteProduct(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Продукт с ID " + productId + " не найден");
        }
        productRepository.deleteById(productId);
    }

    // --- Рецепты и конструктор блюд ---

    @Transactional(readOnly = true)
    public List<CatalogDtos.RecipeDto> searchRecipes(
        Long userId,
        boolean isAdmin,
        Long categoryId,
        boolean onlyFavorites,
        boolean onlyMine,
        String query
    ) {
        return recipeRepository.searchRecipes(
            userId, isAdmin, categoryId, onlyFavorites, onlyMine, query == null ? "" : query.trim()
        ).stream().map(this::toRecipeDto).toList();
    }

    @Transactional(readOnly = true)
    public CatalogDtos.RecipeDto getRecipe(Long userId, boolean isAdmin, Long recipeId) {
        RecipeEntity recipe = findRecipe(recipeId);
        if (!recipe.isSystemRecipe() && !recipe.getAuthor().getId().equals(userId) && !isAdmin) {
            throw new ForbiddenOperationException("Нет доступа к личному рецепту другого пользователя");
        }
        return toRecipeDto(recipe);
    }

    @Transactional
    public CatalogDtos.RecipeDto createRecipe(Long userId, boolean isAdmin, CatalogDtos.CreateOrUpdateRecipeRequest req) {
        UserEntity author = authAndProfileService.findUser(userId);
        RecipeEntity recipe = new RecipeEntity();
        recipe.setAuthor(author);
        recipe.setSystemRecipe(isAdmin);
        return saveOrUpdateRecipeInternal(recipe, req);
    }

    @Transactional
    public CatalogDtos.RecipeDto updateRecipe(
        Long userId,
        boolean isAdmin,
        Long recipeId,
        CatalogDtos.CreateOrUpdateRecipeRequest req
    ) {
        RecipeEntity recipe = findRecipe(recipeId);
        if (!recipe.getAuthor().getId().equals(userId) && !isAdmin) {
            throw new ForbiddenOperationException("Редактировать можно только собственные рецепты");
        }
        return saveOrUpdateRecipeInternal(recipe, req);
    }

    @Transactional
    public CatalogDtos.RecipeDto toggleFavorite(Long userId, boolean isAdmin, Long recipeId) {
        RecipeEntity recipe = findRecipe(recipeId);
        if (!recipe.isSystemRecipe() && !recipe.getAuthor().getId().equals(userId) && !isAdmin) {
            throw new ForbiddenOperationException("Нет доступа к рецепту");
        }
        recipe.setFavorite(!recipe.isFavorite());
        return toRecipeDto(recipeRepository.save(recipe));
    }

    @Transactional
    public void deleteRecipe(Long userId, boolean isAdmin, Long recipeId) {
        RecipeEntity recipe = findRecipe(recipeId);
        if (!recipe.getAuthor().getId().equals(userId) && !isAdmin) {
            throw new ForbiddenOperationException("Удалять можно только собственные рецепты");
        }
        recipeRepository.delete(recipe);
    }

    private CatalogDtos.RecipeDto saveOrUpdateRecipeInternal(
        RecipeEntity recipe,
        CatalogDtos.CreateOrUpdateRecipeRequest req
    ) {
        CategoryEntity category = findCategory(req.categoryId(), CategoryType.RECIPE);
        List<NutritionCalculationService.IngredientInput> calcInputs = new ArrayList<>();
        List<RecipeIngredientEntity> newIngredients = new ArrayList<>();

        for (CatalogDtos.RecipeIngredientDto itemDto : req.ingredients()) {
            ProductEntity product = findProduct(itemDto.productId());
            calcInputs.add(new NutritionCalculationService.IngredientInput(
                product.getCaloriesPer100g(),
                product.getProteinPer100g(),
                product.getFatPer100g(),
                product.getCarbsPer100g(),
                product.getFiberPer100g(),
                itemDto.weightGrams()
            ));
            newIngredients.add(new RecipeIngredientEntity(recipe, product, itemDto.weightGrams()));
        }

        var totals = nutritionService.calculateRecipeTotals(calcInputs);

        recipe.setName(req.name().trim());
        recipe.setDescription(req.description() == null ? "" : req.description().trim());
        recipe.setCategory(category);
        recipe.setServingsCount(req.servingsCount());
        recipe.setCookingTimeMin(req.cookingTimeMin());
        recipe.setTotalWeightG(totals.weightGrams());
        recipe.setTotalCalories(totals.calories());
        recipe.setTotalProtein(totals.protein());
        recipe.setTotalFat(totals.fat());
        recipe.setTotalCarbs(totals.carbs());
        recipe.setTotalFiber(totals.fiber());

        recipe.getIngredients().clear();
        recipe.getIngredients().addAll(newIngredients);

        return toRecipeDto(recipeRepository.save(recipe));
    }

    private void applyProductFields(ProductEntity entity, CatalogDtos.ProductDto dto, CategoryEntity category) {
        double macroCaloriesEstimate = dto.proteinPer100g() * 4.0 + dto.fatPer100g() * 9.0 + dto.carbsPer100g() * 4.0;
        if (dto.caloriesPer100g() == 0.0 && macroCaloriesEstimate > 30.0) {
            throw new BusinessValidationException("Калорийность продукта не соответствует указанному БЖУ");
        }
        entity.setName(dto.name().trim());
        entity.setCategory(category);
        entity.setCaloriesPer100g(dto.caloriesPer100g());
        entity.setProteinPer100g(dto.proteinPer100g());
        entity.setFatPer100g(dto.fatPer100g());
        entity.setCarbsPer100g(dto.carbsPer100g());
        entity.setFiberPer100g(dto.fiberPer100g());
        entity.setDefaultServingG(dto.defaultServingG());
        entity.setBarcode(dto.barcode() != null && !dto.barcode().isBlank() ? dto.barcode().trim() : null);
    }

    public ProductEntity findProduct(Long productId) {
        return productRepository.findById(productId)
            .orElseThrow(() -> new ResourceNotFoundException("Продукт с ID " + productId + " не найден"));
    }

    public RecipeEntity findRecipe(Long recipeId) {
        return recipeRepository.findById(recipeId)
            .orElseThrow(() -> new ResourceNotFoundException("Рецепт с ID " + recipeId + " не найден"));
    }

    private CategoryEntity findCategory(Long categoryId, CategoryType expectedType) {
        CategoryEntity category = categoryRepository.findById(categoryId)
            .orElseThrow(() -> new ResourceNotFoundException("Категория с ID " + categoryId + " не найдена"));
        if (category.getType() != expectedType) {
            throw new BusinessValidationException(
                "Ожидалась категория типа " + expectedType.name() + ", получена " + category.getType().name()
            );
        }
        return category;
    }

    public CatalogDtos.ProductDto toProductDto(ProductEntity p) {
        return new CatalogDtos.ProductDto(
            p.getId(),
            p.getName(),
            p.getCategory().getId(),
            p.getCategory().getName(),
            p.getCaloriesPer100g(),
            p.getProteinPer100g(),
            p.getFatPer100g(),
            p.getCarbsPer100g(),
            p.getFiberPer100g(),
            p.getDefaultServingG(),
            p.getBarcode()
        );
    }

    public CatalogDtos.RecipeDto toRecipeDto(RecipeEntity r) {
        int servings = Math.max(1, r.getServingsCount());
        double perServing = nutritionService.round1(r.getTotalCalories() / servings);
        double per100g = r.getTotalWeightG() > 0.0
            ? nutritionService.round1((r.getTotalCalories() / r.getTotalWeightG()) * 100.0)
            : 0.0;

        List<CatalogDtos.RecipeIngredientDto> ingredientDtos = r.getIngredients().stream()
            .map(ing -> new CatalogDtos.RecipeIngredientDto(
                ing.getProduct().getId(),
                ing.getProduct().getName(),
                ing.getWeightGrams()
            )).toList();

        double fiberTotal = r.getTotalFiber();
        if (fiberTotal <= 0.0 && !r.getIngredients().isEmpty()) {
            fiberTotal = nutritionService.round1(
                r.getIngredients().stream()
                    .mapToDouble(ing -> (ing.getProduct().getFiberPer100g() * ing.getWeightGrams()) / 100.0)
                    .sum()
            );
        }

        return new CatalogDtos.RecipeDto(
            r.getId(),
            r.getName(),
            r.getDescription(),
            r.getCategory().getId(),
            r.getCategory().getName(),
            r.getAuthor().getFullName(),
            r.isSystemRecipe(),
            r.isFavorite(),
            r.getServingsCount(),
            r.getCookingTimeMin(),
            r.getTotalWeightG(),
            r.getTotalCalories(),
            r.getTotalProtein(),
            r.getTotalFat(),
            r.getTotalCarbs(),
            fiberTotal,
            perServing,
            per100g,
            ingredientDtos
        );
    }
}
