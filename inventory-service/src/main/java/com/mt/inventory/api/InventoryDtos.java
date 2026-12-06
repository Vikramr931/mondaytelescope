package com.mt.inventory.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public final class InventoryDtos {
    private InventoryDtos() {}

    public record SetStockRequest(@PositiveOrZero int available) {}

    public record StockResponse(Long skuId, int available, int reserved) {}

    public record ReserveRequest(@NotNull UUID orderId,
                                 @NotNull Long skuId,
                                 @Min(1) @Max(10) int quantity) {}

    public record ReleaseRequest(@NotNull UUID orderId, @NotNull Long skuId) {}

    public record ReservationResponse(UUID orderId, Long skuId, int quantity, String status) {}
}