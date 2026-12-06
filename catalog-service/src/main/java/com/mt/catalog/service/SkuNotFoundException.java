package com.mt.catalog.service;

public class SkuNotFoundException extends RuntimeException {
    public SkuNotFoundException(Long productId, Long skuId) {
        super("SKU " + skuId + " not found on product " + productId);
    }

    public SkuNotFoundException(Long skuId) {
        super("SKU " + skuId + " not found");
    }
}