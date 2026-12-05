package com.rnc.catalogservice.application;

public class CatalogConflictException extends RuntimeException {
    public enum Kind { SKU, CATEGORY_NAME }
    private final Kind kind;

    public CatalogConflictException(Kind kind) {
        this(kind, null);
    }

    public CatalogConflictException(Kind kind, Throwable cause) {
        super("Catalog uniqueness conflict", cause);
        this.kind = kind;
    }

    public Kind kind() { return kind; }
}
