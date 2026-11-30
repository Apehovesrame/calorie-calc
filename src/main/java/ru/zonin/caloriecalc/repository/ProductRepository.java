package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.zonin.caloriecalc.domain.entity.ProductEntity;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<ProductEntity, Long> {

    Optional<ProductEntity> findFirstByBarcode(String barcode);

    Optional<ProductEntity> findFirstByNameIgnoreCase(String name);

    @Query("""
        SELECT p FROM ProductEntity p
        WHERE (:categoryId IS NULL OR p.category.id = :categoryId)
          AND (
              :query IS NULL OR :query = ''
              OR LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%'))
              OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :query, '%'))
          )
        ORDER BY p.verified DESC, p.name ASC
        """)
    List<ProductEntity> searchProducts(
        @Param("categoryId") Long categoryId,
        @Param("query") String query
    );
}
