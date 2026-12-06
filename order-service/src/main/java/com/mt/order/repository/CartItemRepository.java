package com.mt.order.repository;

import com.mt.order.domain.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.Collection;

import java.util.List;
import java.util.UUID;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    List<CartItem> findByCustomerIdOrderByIdAsc(UUID customerId);

    // One atomic statement: insert the row, or if (customer, sku) already exists, update its quantity.
    // Two simultaneous requests for the same SKU can never create two rows.
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO cart_items (customer_id, sku_id, quantity)
            VALUES (:customerId, :skuId, :quantity)
            ON CONFLICT (customer_id, sku_id)
            DO UPDATE SET quantity = EXCLUDED.quantity, updated_at = now()
            """, nativeQuery = true)
    int upsert(@Param("customerId") UUID customerId,
               @Param("skuId") Long skuId,
               @Param("quantity") int quantity);

    @Transactional
    long deleteByCustomerIdAndSkuId(UUID customerId, Long skuId);

    @Transactional
    long deleteByCustomerId(UUID customerId);

    @Transactional
    long deleteByCustomerIdAndSkuIdIn(UUID customerId, Collection<Long> skuIds);
}