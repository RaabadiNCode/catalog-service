package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.domain.Image;
import com.rnc.catalogservice.domain.Money;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// A single SQL snapshot hydrates metadata, variants and options without a collection-page fetch.
public record ProductRow(Long productId, String name, String description, Long categoryId, String imageUrl,
                         String imageAlt, Status status, long version, Instant createdAt, Instant updatedAt,
                         Long variantId, String sku, String variantName, BigDecimal amount, String currency,
                         Boolean active, String axis, String optionValue) {
    static Product assemble(List<ProductRow> rows) {
        ProductRow first = rows.getFirst();
        Map<Long, List<ProductRow>> variants = new LinkedHashMap<>();
        for (ProductRow row : rows) {
            if (row.variantId != null) variants.computeIfAbsent(row.variantId, ignored -> new ArrayList<>()).add(row);
        }
        List<Variant> values = new ArrayList<>();
        for (List<ProductRow> group : variants.values()) {
            ProductRow variant = group.getFirst();
            Map<String, String> options = new LinkedHashMap<>();
            for (ProductRow row : group) if (row.axis != null) options.put(row.axis, row.optionValue);
            values.add(new Variant(variant.sku, variant.variantName, options,
                    new Money(variant.amount, variant.currency), Boolean.TRUE.equals(variant.active)));
        }
        Image image = first.imageUrl == null ? null : new Image(first.imageUrl, first.imageAlt);
        return new Product(first.productId, first.name, first.description, first.categoryId, values, image,
                first.status, first.version, first.createdAt, first.updatedAt);
    }
}
