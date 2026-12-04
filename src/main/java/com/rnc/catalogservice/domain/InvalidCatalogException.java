package com.rnc.catalogservice.domain;

public class InvalidCatalogException extends RuntimeException {
    private final String field;

    public InvalidCatalogException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() { return field; }
}
