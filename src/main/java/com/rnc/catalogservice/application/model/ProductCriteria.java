package com.rnc.catalogservice.application.model;

import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import java.util.Objects;

// Staff filters; shopper queries use a separate repository operation.
public record ProductCriteria(ProductSearch search, Status status, String sku) {
    public ProductCriteria {
        Objects.requireNonNull(search);
        if (sku != null) sku = Variant.canonicalSku(sku);
    }
}
