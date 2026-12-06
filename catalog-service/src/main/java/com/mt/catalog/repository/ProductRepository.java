package com.mt.catalog.repository;

import com.mt.catalog.domain.Product;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "skus")
    Optional<Product> findWithSkusById(Long id);

    @EntityGraph(attributePaths = "skus")
    List<Product> findByCategory(String category);

    @Override
    @EntityGraph(attributePaths = "skus")
    List<Product> findAll();

    boolean existsByName(String name);
}