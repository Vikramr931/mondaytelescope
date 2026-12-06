package com.mt.order.service;

public class EmptyCartException extends RuntimeException {
    public EmptyCartException() {
        super("Your cart is empty");
    }
}