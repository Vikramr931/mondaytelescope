package com.mt.order.api;

import com.mt.order.api.CartDtos.CartResponse;
import com.mt.order.api.CartDtos.SetQuantityRequest;
import com.mt.order.service.CartService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/cart")
public class CartController {

    private static final Logger log = LoggerFactory.getLogger(CartController.class);

    private final CartService service;

    public CartController(CartService service) {
        this.service = service;
    }

    @GetMapping
    public CartResponse get(@AuthenticationPrincipal Jwt jwt) {
        UUID customerId = Principals.customerId(jwt);
        log.debug("[CONTROLLER] GET /cart. customerId={} (read from the token's 'sub' claim)", customerId);
        return service.getCart(customerId);
    }

    @PutMapping("/items/{skuId}")
    public CartResponse setQuantity(@AuthenticationPrincipal Jwt jwt,
                                    @PathVariable Long skuId,
                                    @Valid @RequestBody SetQuantityRequest request) {
        UUID customerId = Principals.customerId(jwt);
        log.debug("[CONTROLLER] PUT /cart/items/{}. customerId={}", skuId, customerId);
        return service.setQuantity(customerId, skuId, request.quantity());
    }

    @DeleteMapping("/items/{skuId}")
    public ResponseEntity<Void> removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable Long skuId) {
        service.removeItem(Principals.customerId(jwt), skuId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@AuthenticationPrincipal Jwt jwt) {
        service.clear(Principals.customerId(jwt));
        return ResponseEntity.noContent().build();
    }
}