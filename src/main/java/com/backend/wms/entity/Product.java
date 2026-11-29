package com.backend.wms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_id", nullable = false)
    private Long id;

    @Column(name = "product_name", nullable = false, length = Integer.MAX_VALUE)
    private String productName;

    @Column(name = "product_sku", nullable = false, length = Integer.MAX_VALUE)
    private String productSku;

    @Column(name = "unit", length = Integer.MAX_VALUE)
    private String unit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "min_stock")
    private Integer minStock;

    @Column(name = "low_stock_notified", nullable = false)
    private boolean lowStockNotified = false;

}