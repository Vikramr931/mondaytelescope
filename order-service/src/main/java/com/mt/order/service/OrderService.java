package com.mt.order.service;

import com.mt.order.api.OrderDtos.OrderResponse;
import com.mt.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;

    public OrderService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list(UUID customerId) {
        List<OrderResponse> result = orders.findByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream().map(OrderMapper::toResponse).toList();
        log.debug("[ORDERS] customerId={} has {} order(s)", customerId, result.size());
        return result;
    }

    @Transactional(readOnly = true)
    public OrderResponse get(UUID customerId, UUID orderId) {
        return orders.findWithItemsByIdAndCustomerId(orderId, customerId)
                .map(OrderMapper::toResponse)
                .orElseThrow(() -> {
                    // The same answer whether the order does not exist or belongs to someone else.
                    log.warn("[ORDERS] orderId={} not found for customerId={}", orderId, customerId);
                    return new OrderNotFoundException(orderId);
                });
    }
}