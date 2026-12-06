package com.mt.order.service;

public class SkuNotFoundException extends RuntimeException {
    public SkuNotFoundException(Long skuId) {
        super("SKU " + skuId + " does not exist in the catalog");
    }
}