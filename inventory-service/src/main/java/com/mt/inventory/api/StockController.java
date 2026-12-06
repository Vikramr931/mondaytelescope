package com.mt.inventory.api;

import com.mt.inventory.api.InventoryDtos.*;
import com.mt.inventory.domain.Stock;
import com.mt.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/stock")
public class StockController {

    private final InventoryService service;

    public StockController(InventoryService service) {
        this.service = service;
    }

    @PutMapping("/{skuId}")
    public StockResponse set(@PathVariable Long skuId, @Valid @RequestBody SetStockRequest request) {
        return toResponse(service.setStock(skuId, request.available()));
    }

    @GetMapping("/{skuId}")
    public StockResponse get(@PathVariable Long skuId) {
        return toResponse(service.getStock(skuId));
    }

    @DeleteMapping("/{skuId}")
public ResponseEntity<Void> delete(@PathVariable Long skuId) {
    service.deleteStock(skuId);
    return ResponseEntity.noContent().build();
}

    private StockResponse toResponse(Stock s) {
        return new StockResponse(s.getSkuId(), s.getAvailable(), s.getReserved());
    }
}   