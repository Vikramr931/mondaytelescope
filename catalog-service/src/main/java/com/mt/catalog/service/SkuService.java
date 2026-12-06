package com.mt.catalog.service;

import com.mt.catalog.api.CatalogDtos.SkuDetailResponse;
import com.mt.catalog.domain.Sku;
import com.mt.catalog.repository.SkuRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SkuService {

    private static final Logger log = LoggerFactory.getLogger(SkuService.class);

    private final SkuRepository skus;

    public SkuService(SkuRepository skus) {
        this.skus = skus;
    }

    @Transactional
    public SkuDetailResponse updatePrice(Long skuId, BigDecimal newPrice) {
        Sku sku = skus.findWithProductById(skuId).orElseThrow(() -> {
            log.warn("Price update failed, SKU not found: skuId={}", skuId);
            return new SkuNotFoundException(skuId);
        });

        BigDecimal oldPrice = sku.getPrice();
        if (oldPrice.compareTo(newPrice) == 0) {   // compareTo, not equals: 999.0 and 999.00 are the same price
            log.info("Price unchanged: skuId={}, price={}", skuId, oldPrice);
            return toDetail(sku);
        }

        sku.changePrice(newPrice);
        skus.saveAndFlush(sku);
        log.info("Price changed: skuId={}, product='{}', {} -> {}. Existing orders keep their snapshot price.",
                skuId, sku.getProduct().getName(), oldPrice, newPrice);
        return toDetail(sku);
    }

    @Transactional(readOnly = true)
    public List<SkuDetailResponse> lookup(Collection<Long> ids) {
        Set<Long> requested = new LinkedHashSet<>(ids);          // drops duplicates, keeps order
        List<Sku> found = skus.findByIdIn(requested);
        log.debug("SKU lookup: requested={}, found={}", requested.size(), found.size());

        if (found.size() < requested.size()) {
            Set<Long> foundIds = found.stream().map(Sku::getId).collect(Collectors.toSet());
            Set<Long> missing = new LinkedHashSet<>(requested);
            missing.removeAll(foundIds);
            log.debug("SKU lookup: these ids do not exist and are left out of the result: {}", missing);
        }
        return found.stream().map(this::toDetail).toList();
    }

    private SkuDetailResponse toDetail(Sku s) {
        return new SkuDetailResponse(s.getId(), s.getProduct().getId(), s.getProduct().getName(),
                s.getSize(), s.getColor(), s.getPrice());
    }
}