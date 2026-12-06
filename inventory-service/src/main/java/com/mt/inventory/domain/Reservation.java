package com.mt.inventory.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "sku_id", nullable = false)
    private Long skuId;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReservationStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Reservation() {}

    public Reservation(UUID orderId, Long skuId, int quantity) {
        this.orderId = orderId;
        this.skuId = skuId;
        this.quantity = quantity;
        this.status = ReservationStatus.RESERVED;
    }

    public void markReleased() { this.status = ReservationStatus.RELEASED; }

    public UUID getOrderId() { return orderId; }
    public Long getSkuId() { return skuId; }
    public int getQuantity() { return quantity; }
    public ReservationStatus getStatus() { return status; }
}