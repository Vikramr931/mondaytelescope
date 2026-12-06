package com.mt.inventory.repository;

import com.mt.inventory.domain.Reservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import com.mt.inventory.domain.ReservationStatus;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    Optional<Reservation> findByOrderIdAndSkuId(UUID orderId, Long skuId);

    // SELECT ... FOR UPDATE: a second release of the same reservation waits
    // here until the first transaction finishes, so stock is never released twice.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.orderId = :orderId and r.skuId = :skuId")
    Optional<Reservation> findForUpdate(@Param("orderId") UUID orderId, @Param("skuId") Long skuId);
    boolean existsBySkuIdAndStatusIn(Long skuId, Collection<ReservationStatus> statuses);
    long deleteBySkuId(Long skuId);
}