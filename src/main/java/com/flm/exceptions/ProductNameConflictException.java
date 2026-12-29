package com.flm.exceptions;

public class ProductNameConflictException extends RuntimeException {
    public ProductNameConflictException() {
        super("A product with this name already exists.");
    }
}
