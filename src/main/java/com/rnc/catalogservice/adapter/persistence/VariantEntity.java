package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.domain.Variant;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "variants", uniqueConstraints = @UniqueConstraint(name = "uk_catalog_variant_sku", columnNames = "sku"),
        indexes = @Index(name = "ix_catalog_variant_product_active", columnList = "product_id,active"))
@Check(constraints = "amount > 0")
public class VariantEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, updatable = false, length = 64)
    private String sku;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private ProductEntity product;
    @Column(nullable = false, length = 160)
    private String name;
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false)
    private boolean active;
    @Column(name = "variant_order", nullable = false)
    private int position;
    @ElementCollection
    @CollectionTable(name = "variant_options", joinColumns = @JoinColumn(name = "variant_id"))
    @MapKeyColumn(name = "axis", length = 32)
    @Column(name = "option_value", nullable = false, length = 100)
    private Map<String, String> options = new HashMap<>();

    protected VariantEntity() { }

    VariantEntity(Variant variant, ProductEntity product, int position) {
        sku = variant.sku();
        this.product = product;
        update(variant, position);
    }

    void update(Variant variant, int position) {
        name = variant.name();
        amount = variant.price().amount();
        currency = variant.price().currency();
        active = variant.active();
        this.position = position;
        options.clear();
        options.putAll(variant.options());
    }

    String sku() { return sku; }
}
