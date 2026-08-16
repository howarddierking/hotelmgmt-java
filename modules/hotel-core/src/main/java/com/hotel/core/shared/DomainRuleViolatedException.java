package com.hotel.core.shared;

import org.axonframework.messaging.commandhandling.CommandExecutionException;
import org.axonframework.messaging.core.HandlerExecutionException;
import org.jspecify.annotations.Nullable;

/**
 * Base type for "the business said no" failures raised by command handlers.
 *
 * <p>Delivery adapters (HTTP, Kafka) map this to a client error without needing to know any
 * concrete domain exception. Anything that is <em>not</em> a rule violation is treated as an
 * infrastructure fault.
 *
 * <p><strong>Why this extends a framework type.</strong> Commands are routed through Axon
 * Server, so a handler's exception crosses a process boundary before the caller sees it. Java
 * exception types do not survive that trip: what arrives is a generic
 * {@link CommandExecutionException} whose cause chain has been flattened into a wrapper
 * message, and {@code catch (DomainRuleViolatedException)} on the calling side never matches.
 * Every rejected business rule would surface as a 500.
 *
 * <p>Axon's answer is the {@code details} payload, which <em>is</em> serialised and carried
 * across the wire. Putting a {@link RuleViolation} there — and reading it back with
 * {@link #violationOf(Throwable)} — is what lets a delivery adapter tell "the business refused
 * this" from "something broke", and lets it report a clean message rather than the framework's
 * nested wrapper text.
 */
public abstract class DomainRuleViolatedException extends CommandExecutionException {

    private final RuleViolation violation;

    /**
     * @param code a stable, machine-readable identifier for the violated rule. It reaches
     *             clients in the HTTP problem document and is what they branch on, so it must
     *             not change casually.
     */
    protected DomainRuleViolatedException(String code, String message) {
        super(message, null, new RuleViolation(code, message));
        this.violation = new RuleViolation(code, message);
    }

    public String code() {
        return violation.code();
    }

    /**
     * Extracts the rule violation from an arbitrary failure, or returns {@code null} if the
     * failure was not a refused business rule.
     *
     * <p>Handles both shapes: an exception thrown in this JVM (still the original type) and one
     * that came back across the command bus (type erased, details preserved).
     */
    public static @Nullable RuleViolation violationOf(Throwable thrown) {
        for (Throwable current = thrown; current != null; current = current.getCause()) {
            if (current instanceof DomainRuleViolatedException domainFailure) {
                return domainFailure.violation;
            }
            if (current instanceof HandlerExecutionException handlerFailure) {
                RuleViolation remote = handlerFailure.<RuleViolation>getDetails(RuleViolation.class)
                                                     .orElse(null);
                if (remote != null) {
                    return remote;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return null;
    }
}
