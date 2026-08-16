package com.hotel.core.shared;

/**
 * The machine-readable half of a refused command.
 *
 * <p>This record is what travels as an Axon exception {@code details} payload, so it survives
 * the trip across the command bus intact — unlike the exception type and its message, which do
 * not. Delivery adapters build their error responses from this rather than from exception text.
 *
 * @param code    stable rule identifier clients branch on, e.g. {@code room.number-already-registered}
 * @param message human-readable explanation, safe to show to a user
 */
public record RuleViolation(String code, String message) {
}
