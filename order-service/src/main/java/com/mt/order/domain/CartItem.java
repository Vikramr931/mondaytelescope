package com.mt.order.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cart_items")
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false, insertable = false, updatable = false)
    private UUID customerId;

    @Column(name = "sku_id", nullable = false, insertable = false, updatable = false)
    private Long skuId;

    @Column(nullable = false, insertable = false, updatable = false)
    private int quantity;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected CartItem() {}

    public Long getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public Long getSkuId() { return skuId; }
    public int getQuantity() { return quantity; }
}