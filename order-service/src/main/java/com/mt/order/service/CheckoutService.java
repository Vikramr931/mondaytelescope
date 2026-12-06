package com.mt.order.service;

import com.mt.order.api.OrderDtos.OrderResponse;
import com.mt.order.client.CatalogClient;
import com.mt.order.client.CatalogClient.CatalogSku;
import com.mt.order.domain.CartItem;
import com.mt.order.domain.CustomerOrder;
import com.mt.order.domain.IdempotencyKey;
import com.mt.order.repository.CartItemRepository;
import com.mt.order.repository.IdempotencyKeyRepository;
import com.mt.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    public record CheckoutResult(OrderResponse order, boolean replayed) {}

    private final CartItemRepository cartItems;
    private final IdempotencyKeyRepository keys;
    private final OrderRepository orders;
    private final CatalogClient catalog;
    private final OrderCreator orderCreator;

    public CheckoutService(CartItemRepository cartItems, IdempotencyKeyRepository keys, OrderRepository orders,
                           CatalogClient catalog, OrderCreator orderCreator) {
        this.cartItems = cartItems;
        this.keys = keys;
        this.orders = orders;
        this.catalog = catalog;
        this.orderCreator = orderCreator;
    }

    public CheckoutResult checkout(UUID customerId, String idempotencyKey) {
        log.debug("[CHECKOUT 1/6] customerId={} checks out with Idempotency-Key='{}'", customerId, idempotencyKey);

        Optional<OrderResponse> replay = findExisting(customerId, idempotencyKey);
        if (replay.isPresent()) {
            log.info("[CHECKOUT 2/6] This key was used before. Returning the original order {} and touching nothing else",
                    replay.get().id());
            return new CheckoutResult(replay.get(), true);
        }
        log.debug("[CHECKOUT 2/6] New key, this is a real checkout");

        List<CartItem> cart = cartItems.findByCustomerIdOrderByIdAsc(customerId);
        log.debug("[CHECKOUT 3/6] Cart read: {} item(s)", cart.size());
        if (cart.isEmpty()) {
            // An identical request may have finished a moment ago and emptied the cart. Check again.
            Optional<OrderResponse> late = findExisting(customerId, idempotencyKey);
            if (late.isPresent()) {
                log.info("[CHECKOUT 3/6] Cart is empty because an identical request just completed. Returning order {}",
                        late.get().id());
                return new CheckoutResult(late.get(), true);
            }
            log.warn("[CHECKOUT FAILED] Cart is empty");
            throw new EmptyCartException();
        }

        Map<Long, CatalogSku> prices = catalog.lookup(cart.stream().map(CartItem::getSkuId).toList());
        List<Long> unavailable = cart.stream().map(CartItem::getSkuId).filter(id -> !prices.containsKey(id)).toList();
        if (!unavailable.isEmpty()) {
            log.warn("[CHECKOUT FAILED] SKU(s) {} no longer exist in the catalog. No order was created and the cart is unchanged",
                    unavailable);
            throw new ItemsUnavailableException(unavailable);
        }

        List<OrderLine> lines = new ArrayList<>();
        for (CartItem item : cart) {
            CatalogSku s = prices.get(item.getSkuId());
            lines.add(new OrderLine(s.id(), s.productId(), s.productName(), s.size(), s.color(), s.price(), item.getQuantity()));
        }
        log.debug("[CHECKOUT 4/6] Snapshot taken. These prices are now fixed for this order: {}", lines);

        try {
            CustomerOrder order = orderCreator.create(customerId, idempotencyKey, lines);
            log.info("[CHECKOUT 6/6] Order created: id={}, status={}, total={}, items={}",
                    order.getId(), order.getStatus(), order.getTotal(), lines.size());
            return new CheckoutResult(OrderMapper.toResponse(order), false);
        } catch (DuplicateCheckoutException e) {
            // The winner has committed by now (our insert waited for it), so its order is readable.
            OrderResponse winner = findExisting(customerId, idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Idempotency key claimed but its order is missing"));
            log.info("[CHECKOUT 6/6] Returning the order of the identical request that won the race: {}", winner.id());
            return new CheckoutResult(winner, true);
        }
    }

    private Optional<OrderResponse> findExisting(UUID customerId, String idempotencyKey) {
        return keys.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                .map(IdempotencyKey::getOrderId)
                .flatMap(orderId -> orders.findWithItemsByIdAndCustomerId(orderId, customerId))
                .map(OrderMapper::toResponse);
    }
}