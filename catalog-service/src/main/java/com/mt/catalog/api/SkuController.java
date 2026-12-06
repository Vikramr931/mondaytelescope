package com.mt.catalog.api;

import com.mt.catalog.api.CatalogDtos.SkuDetailResponse;
import com.mt.catalog.api.CatalogDtos.UpdatePriceRequest;
import com.mt.catalog.service.SkuService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/skus")
public class SkuController {

    private final SkuService service;

    public SkuController(SkuService service) {
        this.service = service;
    }

    // GET /skus?ids=1,2,3  (Spring splits the comma-separated text into a List<Long>)
    @GetMapping
    public List<SkuDetailResponse> lookup(@RequestParam @Size(min = 1, max = 50) List<Long> ids) {
        return service.lookup(ids);
    }

    @PutMapping("/{skuId}/price")
    public SkuDetailResponse updatePrice(@PathVariable Long skuId,
                                         @Valid @RequestBody UpdatePriceRequest request) {
        return service.updatePrice(skuId, request.price());
    }
}