package com.mt.order.service;

import com.mt.order.api.OrderDtos.OrderItemResponse;
import com.mt.order.api.OrderDtos.OrderResponse;
import com.mt.order.domain.CustomerOrder;

import java.util.List;

final class OrderMapper {
    private OrderMapper() {}

    static OrderResponse toResponse(CustomerOrder o) {
        List<OrderItemResponse> items = o.getItems().stream()
                .map(i -> new OrderItemResponse(i.getSkuId(), i.getProductId(), i.getProductName(),
                        i.getSize(), i.getColor(), i.getUnitPrice(), i.getQuantity(), i.lineTotal()))
                .toList();
        return new OrderResponse(o.getId(), o.getStatus().name(),
                o.getCancelReason() == null ? null : o.getCancelReason().name(),
                "INR", o.getTotal(), o.getCreatedAt(), items);
    }
}