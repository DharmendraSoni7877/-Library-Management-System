package com.library.util;

/**
 * Thrown when client input violates business or schema validation rules.
 */
public class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    private final int statusCode;

    public ValidationException(String message) {
        this(400, message);
    }

    public ValidationException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
