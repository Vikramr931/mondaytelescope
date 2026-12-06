package com.mt.catalog.service;

public class LastSkuException extends RuntimeException {
    public LastSkuException(Long productId) {
        super("Cannot delete the last SKU of product " + productId + "; delete the product instead");
    }
}