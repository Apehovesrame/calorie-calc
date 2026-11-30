package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/**
 * JPA-сущность рецепта/блюда из конструктора рецептов (таблица {@code recipes}).
 */
@Entity
@Table(name = "recipes", indexes = {
    @Index(name = "idx_recipes_category", columnList = "category_id"),
    @Index(name = "idx_recipes_author", columnList = "author_user_id")
})
public class RecipeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 140)
    private String name;

    @Column(nullable = false, length = 1500)
    private String description = "";

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private CategoryEntity category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_user_id", nullable = false)
    private UserEntity author;

    @Column(name = "is_system", nullable = false)
    private boolean systemRecipe = false;

    @Column(name = "is_favorite", nullable = false)
    private boolean favorite = false;

    @Column(name = "servings_count", nullable = false)
    private int servingsCount = 1;

    @Column(name = "cooking_time_min", nullable = false)
    private int cookingTimeMin = 15;

    @Column(name = "total_weight_g", nullable = false)
    private double totalWeightG;

    @Column(name = "total_calories", nullable = false)
    private double totalCalories;

    @Column(name = "total_protein", nullable = false)
    private double totalProtein;

    @Column(name = "total_fat", nullable = false)
    private double totalFat;

    @Column(name = "total_carbs", nullable = false)
    private double totalCarbs;

    @Column(name = "total_fiber")
    private Double totalFiber = 0.0;

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<RecipeIngredientEntity> ingredients = new ArrayList<>();

    public RecipeEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public CategoryEntity getCategory() { return category; }
    public void setCategory(CategoryEntity category) { this.category = category; }

    public UserEntity getAuthor() { return author; }
    public void setAuthor(UserEntity author) { this.author = author; }

    public boolean isSystemRecipe() { return systemRecipe; }
    public void setSystemRecipe(boolean systemRecipe) { this.systemRecipe = systemRecipe; }

    public boolean isFavorite() { return favorite; }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }

    public int getServingsCount() { return servingsCount; }
    public void setServingsCount(int servingsCount) { this.servingsCount = servingsCount; }

    public int getCookingTimeMin() { return cookingTimeMin; }
    public void setCookingTimeMin(int cookingTimeMin) { this.cookingTimeMin = cookingTimeMin; }

    public double getTotalWeightG() { return totalWeightG; }
    public void setTotalWeightG(double totalWeightG) { this.totalWeightG = totalWeightG; }

    public double getTotalCalories() { return totalCalories; }
    public void setTotalCalories(double totalCalories) { this.totalCalories = totalCalories; }

    public double getTotalProtein() { return totalProtein; }
    public void setTotalProtein(double totalProtein) { this.totalProtein = totalProtein; }

    public double getTotalFat() { return totalFat; }
    public void setTotalFat(double totalFat) { this.totalFat = totalFat; }

    public double getTotalCarbs() { return totalCarbs; }
    public void setTotalCarbs(double totalCarbs) { this.totalCarbs = totalCarbs; }

    public double getTotalFiber() { return totalFiber != null ? totalFiber : 0.0; }
    public void setTotalFiber(Double totalFiber) { this.totalFiber = totalFiber != null ? totalFiber : 0.0; }

    public List<RecipeIngredientEntity> getIngredients() { return ingredients; }
    public void setIngredients(List<RecipeIngredientEntity> ingredients) { this.ingredients = ingredients; }
}
