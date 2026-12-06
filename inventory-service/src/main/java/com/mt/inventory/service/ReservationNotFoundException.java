package com.mt.inventory.service;

import java.util.UUID;

public class ReservationNotFoundException extends RuntimeException {
    public ReservationNotFoundException(UUID orderId, Long skuId) {
        super("No reservation for order " + orderId + " and SKU " + skuId);
    }
}