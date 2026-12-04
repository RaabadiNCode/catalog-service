package com.rnc.catalogservice.application.model;

import com.rnc.catalogservice.domain.InvalidCatalogException;

public record PageRequest(int page, int size) {
    public PageRequest {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidCatalogException("page", "Page must be nonnegative and size between one and 100");
        }
    }

    public long offset() { return (long) page * size; }
}
