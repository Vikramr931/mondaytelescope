package com.mt.order.domain;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", insertable = false, updatable = false)
    private UUID customerId;

    @Column(name = "idempotency_key", insertable = false, updatable = false)
    private String idempotencyKey;

    @Column(name = "order_id", insertable = false, updatable = false)
    private UUID orderId;

    protected IdempotencyKey() {}

    public UUID getOrderId() { return orderId; }
}