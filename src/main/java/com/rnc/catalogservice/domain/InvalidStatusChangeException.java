package com.rnc.catalogservice.domain;

public class InvalidStatusChangeException extends RuntimeException {
    public InvalidStatusChangeException() {
        super("Product status change is not allowed");
    }
}
