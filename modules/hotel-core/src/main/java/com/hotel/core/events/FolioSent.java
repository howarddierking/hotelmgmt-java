package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.util.UUID;

/**
 * The guest's settled folio has been emailed to them.
 *
 * <p>Written by {@code send_folio}. {@code messageId} is the email gateway's id for the message.
 * Folded by {@code track_folio}, and read {@code by bookingId} by {@code send_folio}.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = FolioSent.NAMESPACE, name = FolioSent.NAME)
public record FolioSent(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        String email,

        String messageId,

        Instant sentAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "FolioSent";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
