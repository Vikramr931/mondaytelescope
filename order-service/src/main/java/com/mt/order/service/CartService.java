package com.mt.order.service;

import com.mt.order.api.CartDtos.CartLineResponse;
import com.mt.order.api.CartDtos.CartResponse;
import com.mt.order.client.CatalogClient;
import com.mt.order.client.CatalogClient.CatalogSku;
import com.mt.order.domain.CartItem;
import com.mt.order.repository.CartItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// Deliberately NOT @Transactional: these methods call the catalog over HTTP, and a database
// connection must never stay open while we wait for another service. Each repository call
// below runs in its own short transaction instead.
@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    static final int MAX_DIFFERENT_ITEMS = 20;

    private final CartItemRepository items;
    private final CatalogClient catalog;

    public CartService(CartItemRepository items, CatalogClient catalog) {
        this.items = items;
        this.catalog = catalog;
    }

    public CartResponse getCart(UUID customerId) {
        List<CartItem> rows = items.findByCustomerIdOrderByIdAsc(customerId);
        log.debug("[CART GET 1/3] customerId={} has {} item(s) in the database", customerId, rows.size());

        Map<Long, CatalogSku> prices = catalog.lookup(skuIds(rows));
        log.debug("[CART GET 2/3] Current catalog data fetched for {} SKU(s)", prices.size());

        CartResponse response = build(rows, prices);
        log.debug("[CART GET 3/3] total={}, readyForCheckout={}", response.total(), response.readyForCheckout());
        return response;
    }

    public CartResponse setQuantity(UUID customerId, Long skuId, int quantity) {
        log.debug("[CART SET 1/4] customerId={} wants skuId={} x {}", customerId, skuId, quantity);
        List<CartItem> existing = items.findByCustomerIdOrderByIdAsc(customerId);

        boolean alreadyInCart = existing.stream().anyMatch(i -> i.getSkuId().equals(skuId));
        if (!alreadyInCart && existing.size() >= MAX_DIFFERENT_ITEMS) {
            log.warn("[CART SET FAILED] Cart is full ({} different items)", existing.size());
            throw new CartFullException(MAX_DIFFERENT_ITEMS);
        }

        Set<Long> toLookUp = new LinkedHashSet<>(skuIds(existing));
        toLookUp.add(skuId);
        Map<Long, CatalogSku> prices = catalog.lookup(toLookUp);           // one call for the whole cart
        log.debug("[CART SET 2/4] Does skuId={} exist in the catalog? {}", skuId, prices.containsKey(skuId));
        if (!prices.containsKey(skuId)) {
            log.warn("[CART SET FAILED] skuId={} is not in the catalog, nothing was saved", skuId);
            throw new SkuNotFoundException(skuId);
        }

        items.upsert(customerId, skuId, quantity);
        log.debug("[CART SET 3/4] Saved with an atomic upsert (insert, or update if the row exists)");

        List<CartItem> rows = items.findByCustomerIdOrderByIdAsc(customerId);
        // Benign race: if the same customer added another SKU in this split second, that line shows as
        // unavailable until the next GET. A cart belongs to one person, so this is acceptable.
        CartResponse response = build(rows, prices);
        log.info("[CART SET 4/4] Cart updated: customerId={}, skuId={}, quantity={}, total={}",
                customerId, skuId, quantity, response.total());
        return response;
    }

    public void removeItem(UUID customerId, Long skuId) {
        long deleted = items.deleteByCustomerIdAndSkuId(customerId, skuId);
        if (deleted == 0) {
            log.warn("[CART REMOVE] skuId={} was not in the cart of customerId={}", skuId, customerId);
            throw new CartItemNotFoundException(skuId);
        }
        log.info("[CART REMOVE] Removed skuId={} from the cart of customerId={}", skuId, customerId);
    }

    public void clear(UUID customerId) {
        long deleted = items.deleteByCustomerId(customerId);
        log.info("[CART CLEAR] Removed {} item(s) from the cart of customerId={}", deleted, customerId);
    }

    private List<Long> skuIds(List<CartItem> rows) {
        return rows.stream().map(CartItem::getSkuId).toList();
    }

    private CartResponse build(List<CartItem> rows, Map<Long, CatalogSku> prices) {
        List<CartLineResponse> lines = new ArrayList<>();
        BigDecimal total = new BigDecimal("0.00");
        boolean ready = !rows.isEmpty();

        for (CartItem row : rows) {
            CatalogSku sku = prices.get(row.getSkuId());
            if (sku == null) {
                log.warn("[CART] skuId={} is in the cart but no longer in the catalog, marking it unavailable",
                        row.getSkuId());
                lines.add(new CartLineResponse(row.getSkuId(), null, null, null, null,
                        null, row.getQuantity(), null, false));
                ready = false;
                continue;
            }
            BigDecimal lineTotal = sku.price().multiply(BigDecimal.valueOf(row.getQuantity()));
            total = total.add(lineTotal);
            lines.add(new CartLineResponse(sku.id(), sku.productId(), sku.productName(), sku.size(),
                    sku.color(), sku.price(), row.getQuantity(), lineTotal, true));
        }
        return new CartResponse("INR", lines, total, ready);
    }
}