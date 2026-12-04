package com.rnc.catalogservice.application;

public class CatalogConflictException extends RuntimeException {
    public enum Kind { SKU, CATEGORY_NAME }
    private final Kind kind;

    public CatalogConflictException(Kind kind) {
        super("Catalog uniqueness conflict");
        this.kind = kind;
    }

    public Kind kind() { return kind; }
}
