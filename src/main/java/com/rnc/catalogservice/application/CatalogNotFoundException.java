package com.rnc.catalogservice.application;

public class CatalogNotFoundException extends RuntimeException {
    public enum Kind { PRODUCT, CATEGORY }
    private final Kind kind;

    public CatalogNotFoundException(Kind kind) {
        super(kind == Kind.PRODUCT ? "Product not found" : "Category not found");
        this.kind = kind;
    }

    public Kind kind() { return kind; }
}
