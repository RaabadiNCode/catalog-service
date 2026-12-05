package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.application.CatalogConflictException;
import org.hibernate.exception.ConstraintViolationException;

final class DatabaseErrors {
    private DatabaseErrors() { }

    static RuntimeException translate(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint) {
                String name = constraint.getConstraintName();
                if ("uk_catalog_variant_sku".equals(name)) {
                    return new CatalogConflictException(CatalogConflictException.Kind.SKU, failure);
                }
                if ("uk_catalog_category_name".equals(name)) {
                    return new CatalogConflictException(CatalogConflictException.Kind.CATEGORY_NAME, failure);
                }
            }
        }
        return failure;
    }
}
