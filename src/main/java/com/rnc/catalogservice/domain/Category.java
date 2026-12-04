package com.rnc.catalogservice.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

public record Category(Long id, String name, String description, long version, Instant createdAt, Instant updatedAt) {
    public Category {
        if ((id != null && id <= 0) || version < 0) throw new InvalidCatalogException("category", "Invalid identity/version");
        name = Text.required("category.name", name, 100);
        description = Text.optional("category.description", description, 1000);
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public String nameKey() { return name.toLowerCase(Locale.ROOT); }

    public Category replace(String name, String description, Instant now) {
        return new Category(id, name, description, version, createdAt, now);
    }
}
