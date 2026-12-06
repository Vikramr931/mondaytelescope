package com.mt.order.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {
    private OrderDtos() {}

    public record OrderItemResponse(Long skuId, Long productId, String productName, String size,
                                    String color, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}

    public record OrderResponse(UUID id, String status, String cancelReason, String currency,
                                BigDecimal total, Instant createdAt, List<OrderItemResponse> items) {}
}