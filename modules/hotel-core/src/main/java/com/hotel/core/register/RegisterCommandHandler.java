package com.hotel.core.register;

import com.hotel.core.events.Registered;
import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventCriteriaBuilder;
import org.axonframework.eventsourcing.annotation.EventSourcedEntity;
import org.axonframework.eventsourcing.annotation.EventSourcingHandler;
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator;
import org.axonframework.messaging.commandhandling.annotation.CommandHandler;
import org.axonframework.messaging.eventhandling.gateway.EventAppender;
import org.axonframework.messaging.eventstreaming.EventCriteria;
import org.axonframework.messaging.eventstreaming.Tag;
import org.axonframework.modelling.annotation.InjectEntity;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Registers a guest account, at most one per email address.
 *
 * <p>The shape here is the template every write slice follows — see
 * {@code docs/adding-a-slice.md}:
 * <ol>
 *   <li>a thin {@code @CommandHandler} that does nothing but source state, decide, and append;</li>
 *   <li>a pure {@code decide} method holding the business rules — no framework types, trivially
 *       unit-testable;</li>
 *   <li>an {@code @EventSourcedEntity State} that declares its consistency boundary and folds
 *       events into it.</li>
 * </ol>
 */
class RegisterCommandHandler {

    /**
     * The {@code @Nullable} on the entity is load-bearing, not decoration. Axon reads it to
     * decide what an empty consistency boundary means: without it, sourcing a boundary that has
     * no events yet fails with {@code EntityNotFoundException}. For a slice whose whole job is
     * to decide whether an account may be created, "no events yet" is the normal case.
     */
    @CommandHandler
    void handle(Register command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state));
    }

    private List<Registered> decide(Register command, @Nullable State state) {
        if (state != null && state.registered) {
            throw new GuestAlreadyRegistered();
        }
        return List.of(new Registered(command.name(), command.email()));
    }

    /**
     * The Dynamic Consistency Boundary for "may this email address be registered?".
     *
     * <p>State is rebuilt from events on every command, but only from the events the decision
     * actually depends on. Axon then appends the resulting event with a condition asserting
     * that nothing new matched that same boundary in the meantime — so two concurrent attempts
     * to register the same address cannot both succeed, while registering two different
     * addresses never contends at all.
     */
    @EventSourcedEntity
    static final class State {

        private boolean registered;

        @EntityCreator
        private State() {
            this.registered = false;
        }

        @EventSourcingHandler
        private void evolve(Registered event) {
            this.registered = true;
        }

        /**
         * Selects the events that form this boundary.
         *
         * <p>Narrow deliberately. Every extra tag or event type widens the boundary, which costs
         * replay time on each command and creates contention with slices that had no business
         * conflicting with this one. Here we need exactly one fact: has anything ever registered
         * this address?
         *
         * <p>{@code Registered.TYPE}, not {@code Registered.class.getName()} — the criteria must
         * match the name events were <em>stored</em> under, which is pinned by {@code @Event} and
         * deliberately independent of the Java package.
         */
        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(EmailAddress email) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.EMAIL, email.value()))
                    .andBeingOneOfTypes(Registered.TYPE);
        }
    }
}
