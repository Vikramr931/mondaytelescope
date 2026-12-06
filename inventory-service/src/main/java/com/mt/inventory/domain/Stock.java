package com.mt.inventory.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "stock")
public class Stock {

    @Id
    @Column(name = "sku_id")
    private Long skuId;

    @Column(nullable = false)
    private int available;

    @Column(nullable = false)
    private int reserved;

    protected Stock() {}

    public Stock(Long skuId, int available) {
        this.skuId = skuId;
        this.available = available;
    }

    public void setAvailable(int available) { this.available = available; }

    public Long getSkuId() { return skuId; }
    public int getAvailable() { return available; }
    public int getReserved() { return reserved; }
}