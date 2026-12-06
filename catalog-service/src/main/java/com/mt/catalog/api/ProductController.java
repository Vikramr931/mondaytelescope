package com.mt.catalog.api;

import com.mt.catalog.api.CatalogDtos.*;
import com.mt.catalog.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/products/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping
    public List<ProductResponse> list(@RequestParam(required = false) String category) {
        return service.list(category);
    }

    @DeleteMapping("/{id}")
public ResponseEntity<Void> delete(@PathVariable Long id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
}

@DeleteMapping("/{productId}/skus/{skuId}")
public ResponseEntity<Void> deleteSku(@PathVariable Long productId, @PathVariable Long skuId) {
    service.deleteSku(productId, skuId);
    return ResponseEntity.noContent().build();
}
}