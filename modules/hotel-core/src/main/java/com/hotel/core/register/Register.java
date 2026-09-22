package com.hotel.core.register;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

/**
 * Register a guest account with the hotel management service.
 *
 * <p>{@link TargetEntityId} tells Axon which consistency boundary to source before the handler
 * runs. It is derived rather than carried as a field, because the caller thinks in terms of
 * "a guest with this email", not in terms of the boundary the decision needs.
 */
public record Register(String name, String email, String password) {

    public Register {
        name = Require.text(name, "name");
        email = Require.text(email, "email");
        password = Require.text(password, "password");
    }

    @TargetEntityId
    private EmailAddress targetEmail() {
        return new EmailAddress(email);
    }
}
