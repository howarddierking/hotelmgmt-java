package com.hotel.api.registration;

import com.hotel.api.BadRequestException;
import com.hotel.core.register.Register;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * HTTP surface for guest registration — the delivery-side counterpart of the
 * {@code register} slice.
 *
 * <p>Handlers stay this thin on purpose: validate shape, translate, dispatch, translate back.
 * Any business rule that appears here is a rule the domain has lost. In particular, "is this
 * email already taken?" is <em>not</em> checked here: that is the slice's consistency boundary,
 * and asking a read model first would be a race, not a rule.
 */
public final class RegistrationRoutes {

    private final CommandGateway commandGateway;

    public RegistrationRoutes(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/registrations", ctx -> {
            var request = ctx.bodyAsClass(RegistrationDtos.RegisterRequest.class);
            validate(request);

            commandGateway.sendAndWait(
                    new Register(request.name().trim(), request.email().trim(), request.password()));

            ctx.status(HttpStatus.CREATED)
               .json(new RegistrationDtos.RegisterResponse(request.email().trim()));
        });
    }

    /**
     * Shape validation only — a malformed request never becomes a command. Whether the address
     * is <em>available</em> is a domain decision, and it comes back as a 409.
     */
    private static void validate(RegistrationDtos.RegisterRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new BadRequestException("name is required");
        }
        if (request.email() == null || request.email().isBlank()) {
            throw new BadRequestException("email is required");
        }
        if (!request.email().contains("@")) {
            throw new BadRequestException("email must be a valid address");
        }
        if (request.password() == null || request.password().isBlank()) {
            throw new BadRequestException("password is required");
        }
    }
}
