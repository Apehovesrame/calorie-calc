package ru.zonin.caloriecalc.domain.entity;

import jakarta.persistence.*;
import ru.zonin.caloriecalc.domain.enums.CategoryType;

/**
 * JPA-сущность категории продуктов и рецептов (таблица {@code categories}).
 */
@Entity
@Table(name = "categories")
public class CategoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoryType type;

    @Column(name = "icon_key", nullable = false, length = 50)
    private String iconKey = "category";

    public CategoryEntity() {
    }

    public CategoryEntity(String name, CategoryType type, String iconKey) {
        this.name = name;
        this.type = type;
        this.iconKey = iconKey;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public CategoryType getType() { return type; }
    public void setType(CategoryType type) { this.type = type; }

    public String getIconKey() { return iconKey; }
    public void setIconKey(String iconKey) { this.iconKey = iconKey; }
}
