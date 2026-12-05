package com.rnc.catalogservice.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public record Product(Long id, String name, String description, Long categoryId, List<Variant> variants,
                      Image image, Status status, long version, Instant createdAt, Instant updatedAt) {
    public Product {
        if ((id != null && id <= 0) || categoryId == null || categoryId <= 0 || version < 0) {
            throw new InvalidCatalogException("product", "Invalid identity/category/version");
        }
        name = Text.required("product.name", name, 160);
        description = Text.optional("product.description", description, 5000);
        if (variants == null || variants.isEmpty() || variants.size() > 100 || variants.stream().anyMatch(Objects::isNull)) {
            throw new InvalidCatalogException("variants", "Must contain between one and 100 variants");
        }
        variants = List.copyOf(variants);
        Set<String> skus = new HashSet<>();
        Set<Map<String, String>> combinations = new HashSet<>();
        Set<String> axes = variants.getFirst().options().keySet();
        String currency = variants.getFirst().price().currency();
        for (Variant variant : variants) {
            if (!skus.add(variant.sku()) || !combinations.add(variant.optionIdentity())
                    || !variant.options().keySet().equals(axes) || !variant.price().currency().equals(currency)) {
                throw new InvalidCatalogException("variants", "SKUs/combinations must be unique and use the same option axes");
            }
        }
        if (status == null || (status == Status.PUBLISHED && variants.stream().noneMatch(Variant::active))) {
            throw new InvalidCatalogException("status", "Published products require an active variant");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public Product replace(String name, String description, Long categoryId, List<Variant> variants,
                           Image image, Instant now) {
        Product replacement = new Product(id, name, description, categoryId, variants, image, status,
                version, createdAt, now);
        replacement.requireRetainedVariants(this);
        return replacement;
    }

    public void requireRetainedVariants(Product previousProduct) {
        Map<String, Variant> updated = variants.stream()
                .collect(Collectors.toMap(Variant::sku, Function.identity()));
        for (Variant previous : previousProduct.variants) {
            Variant next = updated.get(previous.sku());
            if (next == null || !previous.optionIdentity().equals(next.optionIdentity())) {
                throw new InvalidCatalogException("variants", "Retain existing SKUs and option identities; deactivate obsolete variants");
            }
        }
    }

    public Product changeStatus(Status next, Instant now) {
        if (next == null || (status == Status.ARCHIVED && next == Status.PUBLISHED)) {
            throw new InvalidStatusChangeException();
        }
        if (next == status) return this;
        if (next == Status.PUBLISHED && variants.stream().noneMatch(Variant::active)) {
            throw new InvalidStatusChangeException();
        }
        return new Product(id, name, description, categoryId, variants, image, next, version, createdAt, now);
    }
}
