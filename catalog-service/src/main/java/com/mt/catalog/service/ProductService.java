package com.mt.catalog.service;

import com.mt.catalog.api.CatalogDtos.*;
import com.mt.catalog.domain.Product;
import com.mt.catalog.domain.Sku;
import com.mt.catalog.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        if (repository.existsByName(request.name())) {
            log.warn("Create rejected, duplicate name: {}", request.name());
            throw new DuplicateProductException(request.name());
        }
        Product product = new Product(request.name(), request.description(), request.category());
        request.skus().forEach(s -> product.addSku(new Sku(s.size(), s.color(), s.price())));
        Product saved = repository.saveAndFlush(product);
        log.info("Product created: id={}, name={}, skus={}",
                saved.getId(), saved.getName(), saved.getSkus().size());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        log.debug("Get product: id={}", id);
        return repository.findWithSkusById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(String category) {
        log.debug("List products: category={}", category);
        List<Product> products = (category == null || category.isBlank())
                ? repository.findAll()
                : repository.findByCategory(category);
        return products.stream().map(this::toResponse).toList();
    }

    @Transactional
    public void delete(Long id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        repository.delete(product);
        log.info("Product deleted: id={}, name={}", id, product.getName());
    }

    @Transactional
    public void deleteSku(Long productId, Long skuId) {
        Product product = repository.findWithSkusById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));
        Sku sku = product.getSkus().stream()
                .filter(s -> s.getId().equals(skuId))
                .findFirst()
                .orElseThrow(() -> new SkuNotFoundException(productId, skuId));
        if (product.getSkus().size() == 1) {
            log.warn("Delete SKU rejected, last SKU of product: productId={}, skuId={}", productId, skuId);
            throw new LastSkuException(productId);
        }
        product.removeSku(sku);
        log.info("SKU deleted: productId={}, skuId={}", productId, skuId);
    }

    private ProductResponse toResponse(Product p) {
        List<SkuResponse> skus = p.getSkus().stream()
                .map(s -> new SkuResponse(s.getId(), s.getSize(), s.getColor(), s.getPrice()))
                .toList();
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getCategory(), skus);
    }
}