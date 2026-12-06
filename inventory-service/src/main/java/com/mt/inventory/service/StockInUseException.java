package com.mt.inventory.service;

public class StockInUseException extends RuntimeException {
    public StockInUseException(Long skuId) {
        super("Stock for SKU " + skuId + " has active reservations; release them first");
    }
}