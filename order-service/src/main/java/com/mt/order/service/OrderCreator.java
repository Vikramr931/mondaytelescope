package com.mt.order.service;

import com.mt.order.domain.CustomerOrder;
import com.mt.order.domain.OrderItem;
import com.mt.order.repository.CartItemRepository;
import com.mt.order.repository.IdempotencyKeyRepository;
import com.mt.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class OrderCreator {

    private static final Logger log = LoggerFactory.getLogger(OrderCreator.class);

    private final OrderRepository orders;
    private final IdempotencyKeyRepository keys;
    private final CartItemRepository cartItems;

    public OrderCreator(OrderRepository orders, IdempotencyKeyRepository keys, CartItemRepository cartItems) {
        this.orders = orders;
        this.keys = keys;
        this.cartItems = cartItems;
    }

    // Everything in here commits together or not at all.
    @Transactional
    CustomerOrder create(UUID customerId, String idempotencyKey, List<OrderLine> lines) {
        log.debug("[CHECKOUT 5/6] Transaction started. Building the order from {} snapshotted line(s)", lines.size());

        CustomerOrder order = new CustomerOrder(customerId);
        lines.forEach(l -> order.addItem(new OrderItem(l.skuId(), l.productId(), l.productName(),
                l.size(), l.color(), l.unitPrice(), l.quantity())));
        orders.saveAndFlush(order);
        log.debug("[CHECKOUT 5/6] Order saved: id={}, status={}, total={}", order.getId(), order.getStatus(), order.getTotal());

        int claimed = keys.claim(customerId, idempotencyKey, order.getId());
        if (claimed == 0) {
            log.info("[CHECKOUT 5/6] Lost the race: an identical request claimed this key first. Rolling back our order.");
            throw new DuplicateCheckoutException();
        }
        log.debug("[CHECKOUT 5/6] Idempotency key claimed for this order");

        long removed = cartItems.deleteByCustomerIdAndSkuIdIn(customerId, lines.stream().map(OrderLine::skuId).toList());
        log.debug("[CHECKOUT 5/6] Removed {} item(s) from the cart", removed);

        // Milestone 6: write the "ReserveStock" outbox row here, inside this same transaction.
        return order;
    }
}