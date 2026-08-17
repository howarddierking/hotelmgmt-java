package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

/**
 * A guest now has an account with the hotel management service.
 *
 * <p>Events are the one thing slices genuinely share, so they live in their own package rather
 * than inside any single slice. A slice may add events here and subscribe to events another
 * slice wrote; it must never reach into another slice's package for anything else.
 *
 * <p>{@code email} is tagged and {@code name} is not, because tags exist to be *selected on*
 * and only the email identifies which guest this is. Tagging is not free — every tag widens
 * what a boundary can pull back — so tag what a decision needs to find, not everything present.
 *
 * <h2>Why the name is pinned</h2>
 * <p>{@link Event} fixes the name this event is stored under, independently of its Java package
 * and class name. Axon's default resolver derives the stored type from the fully qualified
 * class name, which quietly makes every package a permanent part of the event store's contract:
 * move or rename the class and {@code EventCriteria} stops matching the events already written.
 * That failure is silent — the boundary comes back empty, the decision still runs, and it runs
 * blind, so a uniqueness check simply starts saying yes.
 *
 * <p>Treat {@link #TYPE} as permanent: changing it is an event-store migration, not a refactor.
 */
@Event(namespace = Registered.NAMESPACE, name = Registered.NAME)
public record Registered(

        String name,

        @EventTag(key = HotelTags.EMAIL)
        String email
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "Registered";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
