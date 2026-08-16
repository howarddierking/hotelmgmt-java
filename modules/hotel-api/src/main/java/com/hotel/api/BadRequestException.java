package com.hotel.api;

/**
 * Malformed or incomplete request payload — a client mistake, caught at the edge before a
 * command is ever constructed. Distinct from a domain rule violation, which is a
 * well-formed request the business refused.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
