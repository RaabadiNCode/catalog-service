package com.rnc.catalogservice.application.model;

import java.util.List;
import java.util.function.Function;

public record Page<T>(List<T> items, PageRequest request, long totalElements) {
    public Page {
        items = List.copyOf(items);
        if (request == null || items.size() > request.size() || totalElements < 0) {
            throw new IllegalArgumentException("Invalid page result");
        }
    }

    public <R> Page<R> map(Function<T, R> mapper) {
        return new Page<>(items.stream().map(mapper).toList(), request, totalElements);
    }
}
