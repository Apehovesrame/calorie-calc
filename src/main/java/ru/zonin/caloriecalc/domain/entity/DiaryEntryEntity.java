package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;
import ru.zonin.caloriecalc.domain.enums.DiaryItemType;
import ru.zonin.caloriecalc.domain.enums.MealType;

/**
 * JPA-сущность записи дневника питания (таблица {@code diary_entries}).
 */
@Entity
@Table(name = "diary_entries", indexes = {
    @Index(name = "idx_diary_user_date", columnList = "user_id, date_iso")
})
public class DiaryEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "date_iso", nullable = false, length = 10)
    private String dateIso;

    @Column(name = "time_hh_mm", nullable = false, length = 5)
    private String timeHhMm;

    @Enumerated(EnumType.STRING)
    @Column(name = "meal_type", nullable = false, length = 20)
    private MealType mealType;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private DiaryItemType itemType;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "recipe_id")
    private Long recipeId;

    @Column(name = "item_name", nullable = false, length = 160)
    private String itemName;

    @Column(name = "weight_grams", nullable = false)
    private double weightGrams;

    @Column(nullable = false)
    private double calories;

    @Column(nullable = false)
    private double protein;

    @Column(nullable = false)
    private double fat;

    @Column(nullable = false)
    private double carbs;

    @Column(name = "fiber")
    private Double fiber = 0.0;

    public DiaryEntryEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }

    public String getDateIso() { return dateIso; }
    public void setDateIso(String dateIso) { this.dateIso = dateIso; }

    public String getTimeHhMm() { return timeHhMm; }
    public void setTimeHhMm(String timeHhMm) { this.timeHhMm = timeHhMm; }

    public MealType getMealType() { return mealType; }
    public void setMealType(MealType mealType) { this.mealType = mealType; }

    public DiaryItemType getItemType() { return itemType; }
    public void setItemType(DiaryItemType itemType) { this.itemType = itemType; }

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }

    public Long getRecipeId() { return recipeId; }
    public void setRecipeId(Long recipeId) { this.recipeId = recipeId; }

    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }

    public double getWeightGrams() { return weightGrams; }
    public void setWeightGrams(double weightGrams) { this.weightGrams = weightGrams; }

    public double getCalories() { return calories; }
    public void setCalories(double calories) { this.calories = calories; }

    public double getProtein() { return protein; }
    public void setProtein(double protein) { this.protein = protein; }

    public double getFat() { return fat; }
    public void setFat(double fat) { this.fat = fat; }

    public double getCarbs() { return carbs; }
    public void setCarbs(double carbs) { this.carbs = carbs; }

    public double getFiber() { return fiber != null ? fiber : 0.0; }
    public void setFiber(Double fiber) { this.fiber = fiber != null ? fiber : 0.0; }
}
