package com.rnc.catalogservice.application.model;

import com.rnc.catalogservice.domain.Image;
import com.rnc.catalogservice.domain.Money;
import com.rnc.catalogservice.domain.Variant;
import java.time.Instant;
import java.util.List;

// Separate read projection cannot accidentally be saved as the full staff aggregate.
public record PublishedProduct(Long id, String name, String description, Long categoryId, List<Variant> variants,
                               Money priceFrom, Image image, long version, Instant createdAt, Instant updatedAt) {
    public PublishedProduct { variants = List.copyOf(variants); }
}
