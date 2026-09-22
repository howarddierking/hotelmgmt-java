package com.hotel.api.registration;

/**
 * The HTTP wire contract for guest registration.
 *
 * <p>These types exist so the API can be versioned and reshaped without touching the domain,
 * and so a change to an event cannot silently alter what clients receive. Mapping is explicit
 * and one-directional, and lives right here.
 */
final class RegistrationDtos {

    record RegisterRequest(String name, String email, String password) {
    }

    /**
     * Deliberately echoes only the email. There is no guest identifier in the event model yet —
     * the email <em>is</em> the identity — so inventing one here would put a value on the wire
     * that the domain cannot honour.
     */
    record RegisterResponse(String email) {
    }

    private RegistrationDtos() {
    }
}
