package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.zonin.caloriecalc.domain.entity.RecipeEntity;

import java.util.List;

public interface RecipeRepository extends JpaRepository<RecipeEntity, Long> {

    @Query("""
        SELECT r FROM RecipeEntity r
        WHERE (r.systemRecipe = true OR r.author.id = :userId OR :isAdmin = true)
          AND (:categoryId IS NULL OR r.category.id = :categoryId)
          AND (:onlyFavorites = false OR r.favorite = true)
          AND (:onlyMine = false OR r.author.id = :userId)
          AND (:query IS NULL OR :query = '' OR LOWER(r.name) LIKE LOWER(CONCAT('%', :query, '%')))
        ORDER BY r.favorite DESC, r.id DESC
        """)
    List<RecipeEntity> searchRecipes(
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin,
        @Param("categoryId") Long categoryId,
        @Param("onlyFavorites") boolean onlyFavorites,
        @Param("onlyMine") boolean onlyMine,
        @Param("query") String query
    );
}
