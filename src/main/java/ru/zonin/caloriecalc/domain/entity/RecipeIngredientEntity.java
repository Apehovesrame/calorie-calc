package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

/**
 * JPA-сущность ингредиента внутри рецепта (таблица {@code recipe_ingredients}).
 */
@Entity
@Table(name = "recipe_ingredients")
public class RecipeIngredientEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private RecipeEntity recipe;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private ProductEntity product;

    @Column(name = "weight_grams", nullable = false)
    private double weightGrams;

    public RecipeIngredientEntity() {
    }

    public RecipeIngredientEntity(RecipeEntity recipe, ProductEntity product, double weightGrams) {
        this.recipe = recipe;
        this.product = product;
        this.weightGrams = weightGrams;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public RecipeEntity getRecipe() { return recipe; }
    public void setRecipe(RecipeEntity recipe) { this.recipe = recipe; }

    public ProductEntity getProduct() { return product; }
    public void setProduct(ProductEntity product) { this.product = product; }

    public double getWeightGrams() { return weightGrams; }
    public void setWeightGrams(double weightGrams) { this.weightGrams = weightGrams; }
}
