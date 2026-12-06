package com.mt.order.service;

public class CatalogUnavailableException extends RuntimeException {
    public CatalogUnavailableException(Throwable cause) {
        super("The catalog is not available right now, please try again shortly", cause);
    }
}