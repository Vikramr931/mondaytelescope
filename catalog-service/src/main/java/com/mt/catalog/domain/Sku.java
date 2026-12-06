package com.mt.catalog.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "skus")
public class Sku {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false)
    private String size;

    @Column(nullable = false)
    private String color;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    protected Sku() {}

    public Sku(String size, String color, BigDecimal price) {
        this.size = size;
        this.color = color;
        this.price = price;
    }

    void setProduct(Product product) { this.product = product; }

    public Long getId() { return id; }
    public String getSize() { return size; }
    public String getColor() { return color; }
    public BigDecimal getPrice() { return price; }
    public Product getProduct() { return product; }
    public void changePrice(BigDecimal newPrice) { this.price = newPrice; }
}