package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.CategoryEntity;
import ru.zonin.caloriecalc.domain.enums.CategoryType;

import java.util.List;

public interface CategoryRepository extends JpaRepository<CategoryEntity, Long> {
    List<CategoryEntity> findAllByTypeOrderByNameAsc(CategoryType type);
}
