package com.mt.inventory.service;

public class StockNotFoundException extends RuntimeException {
    public StockNotFoundException(Long skuId) {
        super("No stock record for SKU " + skuId);
    }
}