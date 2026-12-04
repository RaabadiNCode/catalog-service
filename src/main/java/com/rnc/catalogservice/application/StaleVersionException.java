package com.rnc.catalogservice.application;

public class StaleVersionException extends RuntimeException {
    public StaleVersionException() { super("Catalog version is stale"); }
}
