package com.mt.order.repository;

import com.mt.order.domain.IdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, Long> {

    Optional<IdempotencyKey> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    // Returns 1 if we won the key, 0 if another request already holds it. If a concurrent request is
    // still inserting the same key, PostgreSQL makes this statement wait until that transaction ends.
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO idempotency_keys (customer_id, idempotency_key, order_id)
            VALUES (:customerId, :idemKey, :orderId)
            ON CONFLICT (customer_id, idempotency_key) DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("customerId") UUID customerId,
              @Param("idemKey") String idemKey,
              @Param("orderId") UUID orderId);
}