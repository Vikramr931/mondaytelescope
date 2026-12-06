package com.mt.catalog.repository;

import com.mt.catalog.domain.Sku;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SkuRepository extends JpaRepository<Sku, Long> {

    // Each Sku points to its Product, so we load the product in the same query.
    // Without this, reading the product name for N SKUs would run N extra queries.
    @EntityGraph(attributePaths = "product")
    Optional<Sku> findWithProductById(Long id);

    @EntityGraph(attributePaths = "product")
    List<Sku> findByIdIn(Collection<Long> ids);
}