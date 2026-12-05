package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "products", indexes = @Index(name = "ix_catalog_product_status_category", columnList = "status,category_id"))
public class ProductEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 160)
    private String name;
    @Column(nullable = false, length = 5000)
    private String description;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private CategoryEntity category;
    @Column(name = "image_url", length = 2048)
    private String imageUrl;
    @Column(name = "image_alt", length = 160)
    private String imageAlt;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private Status status;
    @Version
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProductEntity() { }

    ProductEntity(Product product, CategoryEntity category) {
        name = product.name();
        description = product.description();
        this.category = category;
        imageUrl = product.image() == null ? null : product.image().url();
        imageAlt = product.image() == null ? null : product.image().alt();
        status = product.status();
        createdAt = product.createdAt();
        updatedAt = product.updatedAt();
    }

    Long id() { return id; }
}
