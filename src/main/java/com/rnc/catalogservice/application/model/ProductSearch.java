package com.rnc.catalogservice.application.model;

import com.rnc.catalogservice.domain.InvalidCatalogException;
import java.util.List;
import java.util.Locale;

public record ProductSearch(PageRequest page, String query, Long categoryId, Sort sort) {
    public ProductSearch {
        if (page == null) throw new InvalidCatalogException("page", "Page is required");
        query = query == null ? "" : query;
        if (query.length() > 100 || query.codePoints().anyMatch(Character::isISOControl)
                || (!query.isBlank() && query.strip().split("(?U)\\s+").length > 10)) {
            throw new InvalidCatalogException("q", "Search requires at most 100 characters and ten terms without controls");
        }
        query = query.strip();
        if (categoryId != null && categoryId <= 0) throw new InvalidCatalogException("categoryId", "Must be positive");
        if (sort == null) sort = Sort.NAME_ASC;
    }

    public List<String> terms() {
        return query.isEmpty() ? List.of() : List.of(query.toLowerCase(Locale.ROOT).split("(?U)\\s+"));
    }
}
