package com.mt.inventory.service;

import com.mt.inventory.domain.Reservation;
import com.mt.inventory.domain.ReservationStatus;
import com.mt.inventory.domain.Stock;
import com.mt.inventory.repository.ReservationRepository;
import com.mt.inventory.repository.StockRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

import java.util.Optional;
import java.util.UUID;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final StockRepository stockRepository;
    private final ReservationRepository reservationRepository;

    public InventoryService(StockRepository stockRepository,
                            ReservationRepository reservationRepository) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional
    public Stock setStock(Long skuId, int available) {
        Stock stock = stockRepository.findById(skuId)
                .map(existing -> {
                    existing.setAvailable(available);
                    return existing;
                })
                .orElseGet(() -> new Stock(skuId, available));
        Stock saved = stockRepository.saveAndFlush(stock);
        log.info("Stock set: sku={}, available={}", skuId, available);
        return saved;
    }

    @Transactional(readOnly = true)
    public Stock getStock(Long skuId) {
        return stockRepository.findById(skuId)
                .orElseThrow(() -> new StockNotFoundException(skuId));
    }

    @Transactional
    public Reservation reserve(UUID orderId, Long skuId, int quantity) {
        try (MDC.MDCCloseable ignored = MDC.putCloseable("orderId", orderId.toString())) {
            log.debug("Reserve requested: sku={}, qty={}", skuId, quantity);

            Optional<Reservation> existing = reservationRepository.findByOrderIdAndSkuId(orderId, skuId);
            if (existing.isPresent()) {
                log.info("Duplicate reserve ignored, returning existing reservation: sku={}", skuId);
                return existing.get();
            }

            int updated = stockRepository.reserve(skuId, quantity);
            if (updated == 0) {
                if (!stockRepository.existsById(skuId)) {
                    log.warn("Reserve failed, unknown SKU: sku={}", skuId);
                    throw new StockNotFoundException(skuId);
                }
                log.warn("Reserve failed, insufficient stock: sku={}, requested={}", skuId, quantity);
                throw new InsufficientStockException(skuId, quantity);
            }

            Reservation reservation = reservationRepository.saveAndFlush(
                    new Reservation(orderId, skuId, quantity));
            log.info("Stock reserved: sku={}, qty={}", skuId, quantity);
            return reservation;
        }
    }

    @Transactional
    public Reservation release(UUID orderId, Long skuId) {
        try (MDC.MDCCloseable ignored = MDC.putCloseable("orderId", orderId.toString())) {
            Reservation reservation = reservationRepository.findForUpdate(orderId, skuId)
                    .orElseThrow(() -> {
                        log.warn("Release failed, reservation not found: sku={}", skuId);
                        return new ReservationNotFoundException(orderId, skuId);
                    });

            if (reservation.getStatus() == ReservationStatus.RELEASED) {
                log.info("Duplicate release ignored: sku={}", skuId);
                return reservation;
            }
            if (reservation.getStatus() == ReservationStatus.COMMITTED) {
                log.warn("Release rejected, reservation already committed: sku={}", skuId);
                throw new InvalidReservationStateException("Reservation is already committed");
            }

            stockRepository.release(skuId, reservation.getQuantity());
            reservation.markReleased();
            log.info("Stock released: sku={}, qty={}", skuId, reservation.getQuantity());
            return reservation;
        }
    }

    @Transactional
public void deleteStock(Long skuId) {
    if (!stockRepository.existsById(skuId)) {
        throw new StockNotFoundException(skuId);
    }
    if (reservationRepository.existsBySkuIdAndStatusIn(
            skuId, List.of(ReservationStatus.RESERVED, ReservationStatus.COMMITTED))) {
        log.warn("Delete stock rejected, active reservations exist: sku={}", skuId);
        throw new StockInUseException(skuId);
    }
    long history = reservationRepository.deleteBySkuId(skuId);   // only RELEASED rows are left
    stockRepository.deleteById(skuId);
    log.info("Stock deleted: sku={}, releasedReservationsRemoved={}", skuId, history);
}
}