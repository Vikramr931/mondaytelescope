package com.mt.order.client;

import com.mt.order.service.CatalogUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class CatalogClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogClient.class);

    // The shape of catalog-service's GET /skus response. We copy only what we need.
    public record CatalogSku(Long id, Long productId, String productName,
                             String size, String color, BigDecimal price) {}

    private final RestClient rest;

    public CatalogClient(RestClient catalogRestClient) {
        this.rest = catalogRestClient;
    }

    /** Returns the SKUs that exist, keyed by id. Ids the catalog does not know are simply absent. */
    public Map<Long, CatalogSku> lookup(Collection<Long> skuIds) {
        if (skuIds.isEmpty()) {
            return Map.of();
        }
        String ids = skuIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        log.debug("[CATALOG] Calling GET /skus?ids={}", ids);
        long start = System.nanoTime();
        try {
            List<CatalogSku> found = rest.get()
                    .uri("/skus?ids={ids}", ids)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<CatalogSku>>() {});
            Map<Long, CatalogSku> byId = new LinkedHashMap<>();
            if (found != null) {
                found.forEach(s -> byId.put(s.id(), s));
            }
            log.debug("[CATALOG] Answered in {} ms: asked for {} SKU(s), got {}",
                    (System.nanoTime() - start) / 1_000_000, skuIds.size(), byId.size());
            return byId;
        } catch (RestClientException e) {
            // Covers connection refused, timeouts and error responses alike.
            log.warn("[CATALOG] Call failed after {} ms: {}", (System.nanoTime() - start) / 1_000_000, e.toString());
            throw new CatalogUnavailableException(e);
        }
    }
}