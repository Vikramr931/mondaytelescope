package com.mt.catalog.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record SkuRequest(
            @NotBlank @Size(max = 10) String size,
            @NotBlank @Size(max = 30) String color,
            @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal price) {}

    public record CreateProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 50) String category,
            @NotEmpty @Valid List<SkuRequest> skus) {}

    public record SkuResponse(Long id, String size, String color, BigDecimal price) {}

    public record ProductResponse(Long id, String name, String description,
                                  String category, List<SkuResponse> skus) {}
public record UpdatePriceRequest(
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal price) {}

public record SkuDetailResponse(Long id, Long productId, String productName,
                                String size, String color, BigDecimal price) {}
}