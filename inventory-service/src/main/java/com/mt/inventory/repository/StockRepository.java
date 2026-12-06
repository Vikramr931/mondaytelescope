package com.mt.inventory.repository;

import com.mt.inventory.domain.Stock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<Stock, Long> {

    // Atomic check-and-decrement. Returns the number of rows updated:
    // 1 = reserved, 0 = not enough stock (or no such SKU).
    @Modifying
    @Query("""
            update Stock s
               set s.available = s.available - :qty,
                   s.reserved  = s.reserved + :qty
             where s.skuId = :skuId and s.available >= :qty
            """)
    int reserve(@Param("skuId") Long skuId, @Param("qty") int qty);

    @Modifying
    @Query("""
            update Stock s
               set s.available = s.available + :qty,
                   s.reserved  = s.reserved - :qty
             where s.skuId = :skuId
            """)
    int release(@Param("skuId") Long skuId, @Param("qty") int qty);
}