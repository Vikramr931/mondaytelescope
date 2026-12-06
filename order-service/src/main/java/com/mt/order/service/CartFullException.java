package com.mt.order.service;

public class CartFullException extends RuntimeException {
    public CartFullException(int max) {
        super("A cart can hold at most " + max + " different items");
    }
}