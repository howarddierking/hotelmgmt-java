package com.hotel.core.register;

/**
 * The identity of this slice's Dynamic Consistency Boundary.
 *
 * <p>Note what this is <em>not</em>: it is not "the Guest aggregate id". This slice does not
 * decide anything about a guest's lifecycle — it decides whether an email address is still
 * free to register. The natural boundary for that question is the address itself, so that is
 * the entity id.
 *
 * <p>Each slice picks the boundary its own decision needs. A later slice about the same guest
 * is free to key on something else entirely without negotiating with this one.
 */
public record EmailAddress(String value) {

    public EmailAddress {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Email address cannot be null or blank");
        }
        value = value.trim();
    }

    @Override
    public String toString() {
        return value;
    }
}
