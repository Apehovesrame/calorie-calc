package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;

import java.util.List;

public interface ProductRepository extends JpaRepository<ProductEntity, Long> {

    @Query("""
        SELECT p FROM ProductEntity p
        WHERE (:categoryId IS NULL OR p.category.id = :categoryId)
          AND (:query IS NULL OR :query = '' OR LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%')))
        ORDER BY p.verified DESC, p.name ASC
        """)
    List<ProductEntity> searchProducts(
        @Param("categoryId") Long categoryId,
        @Param("query") String query
    );
}
