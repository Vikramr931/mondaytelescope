package com.mt.order.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;
import java.util.List;

public final class CartDtos {
    private CartDtos() {}

    public record SetQuantityRequest(@Min(1) @Max(10) int quantity) {}

    // productName, size, color, unitPrice and lineTotal are null when available is false
    // (the SKU was removed from the catalog after it was added to the cart).
    public record CartLineResponse(Long skuId, Long productId, String productName,
                                   String size, String color, BigDecimal unitPrice,
                                   int quantity, BigDecimal lineTotal, boolean available) {}

    public record CartResponse(String currency, List<CartLineResponse> items,
                               BigDecimal total, boolean readyForCheckout) {}
}