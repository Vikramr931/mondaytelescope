package com.mt.order.service;

public class CartItemNotFoundException extends RuntimeException {
    public CartItemNotFoundException(Long skuId) {
        super("SKU " + skuId + " is not in your cart");
    }
}