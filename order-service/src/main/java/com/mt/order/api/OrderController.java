package com.mt.order.api;

import com.mt.order.api.OrderDtos.OrderResponse;
import com.mt.order.service.CheckoutService;
import com.mt.order.service.CheckoutService.CheckoutResult;
import com.mt.order.service.OrderService;
import jakarta.validation.constraints.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final CheckoutService checkoutService;
    private final OrderService orderService;

    public OrderController(CheckoutService checkoutService, OrderService orderService) {
        this.checkoutService = checkoutService;
        this.orderService = orderService;
    }

    @PostMapping("/checkout")
    public ResponseEntity<OrderResponse> checkout(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key")
            @Pattern(regexp = "[A-Za-z0-9._-]{8,100}",
                     message = "must be 8 to 100 characters: letters, digits, dot, dash or underscore") String idempotencyKey) {
        UUID customerId = Principals.customerId(jwt);
        log.debug("[CONTROLLER] POST /checkout. customerId={} (from the token)", customerId);

        CheckoutResult result = checkoutService.checkout(customerId, idempotencyKey);
        // 202 Accepted: the order exists, but stock reservation and payment have not happened yet.
        return ResponseEntity.accepted()
                .location(URI.create("/orders/" + result.order().id()))
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result.order());
    }

    @GetMapping("/orders")
    public List<OrderResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return orderService.list(Principals.customerId(jwt));
    }

    @GetMapping("/orders/{id}")
    public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return orderService.get(Principals.customerId(jwt), id);
    }
}