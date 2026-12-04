package com.rnc.catalogservice.application.model;

import com.rnc.catalogservice.domain.Image;
import com.rnc.catalogservice.domain.Variant;
import com.rnc.catalogservice.domain.InvalidCatalogException;
import java.util.List;
import java.util.Objects;

public record ProductInput(String name, String description, Long categoryId, List<Variant> variants, Image image) {
    public ProductInput {
        if (variants != null && variants.stream().anyMatch(Objects::isNull)) {
            throw new InvalidCatalogException("variants", "Variants must not contain null entries");
        }
        variants = variants == null ? null : List.copyOf(variants);
    }
}
