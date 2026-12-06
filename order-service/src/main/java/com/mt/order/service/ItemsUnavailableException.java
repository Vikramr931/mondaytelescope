package com.mt.order.service;

import java.util.List;

public class ItemsUnavailableException extends RuntimeException {
    public ItemsUnavailableException(List<Long> skuIds) {
        super("These items are no longer available, remove them from your cart: " + skuIds);
    }
}