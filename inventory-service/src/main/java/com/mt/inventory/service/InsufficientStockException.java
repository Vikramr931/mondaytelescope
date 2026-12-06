package com.mt.inventory.service;

public class InsufficientStockException extends RuntimeException {
    public InsufficientStockException(Long skuId, int requested) {
        super("Not enough stock for SKU " + skuId + " (requested " + requested + ")");
    }
}