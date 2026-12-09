package com.hotel.core.events;

import org.axonframework.messaging.core.MessageType;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the names events are stored under.
 *
 * <p>This test exists because of a failure that is invisible without it. Axon's default
 * resolver derives an event's stored type from its fully qualified class name, so moving an
 * event to a different package changes the name new events are written under while leaving the
 * old ones as they were. {@code EventCriteria} then matches neither reliably, the consistency
 * boundary comes back empty, and the decision still runs — blind. A uniqueness rule simply
 * starts saying yes. Nothing throws, no test fails, and the corruption is already durable in
 * the event store by the time anyone notices.
 *
 * <p>That is not hypothetical: it happened in this repository when the slices were flattened
 * out of their original {@code room/} grouping, and the duplicate it let through is what
 * prompted both the {@code @Event} annotations and this test.
 *
 * <p>So: <strong>add a case here for every event.</strong> These strings are the event store's
 * contract. Changing one is a migration, and this test failing is the correct and only warning
 * you will get.
 */
class EventNamingTest {

    private final AnnotationMessageTypeResolver resolver = new AnnotationMessageTypeResolver();

    @Test
    void registeredIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(Registered.class))
                .contains(new MessageType(new QualifiedName("hotel", "Registered")));
    }

    @Test
    void roomAddedIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(RoomAdded.class))
                .contains(new MessageType(new QualifiedName("hotel", "RoomAdded")));
    }

    @Test
    void availabilityRolledIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(AvailabilityRolled.class))
                .contains(new MessageType(new QualifiedName("hotel", "AvailabilityRolled")));
    }

    @Test
    void roomBookedIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(RoomBooked.class))
                .contains(new MessageType(new QualifiedName("hotel", "RoomBooked")));
    }

    @Test
    void bookingWindowExtendedIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(BookingWindowExtended.class))
                .contains(new MessageType(new QualifiedName("hotel", "BookingWindowExtended")));
    }

    @Test
    void checkedInIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(CheckedIn.class))
                .contains(new MessageType(new QualifiedName("hotel", "CheckedIn")));
    }

    @Test
    void checkedOutIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(CheckedOut.class))
                .contains(new MessageType(new QualifiedName("hotel", "CheckedOut")));
    }

    @Test
    void roomReadiedIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(RoomReadied.class))
                .contains(new MessageType(new QualifiedName("hotel", "RoomReadied")));
    }

    @Test
    void guestLeftHotelIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(GuestLeftHotel.class))
                .contains(new MessageType(new QualifiedName("hotel", "GuestLeftHotel")));
    }

    @Test
    void guestArrivedAtHotelIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(GuestArrivedAtHotel.class))
                .contains(new MessageType(new QualifiedName("hotel", "GuestArrivedAtHotel")));
    }

    @Test
    void folioSettledIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(FolioSettled.class))
                .contains(new MessageType(new QualifiedName("hotel", "FolioSettled")));
    }

    @Test
    void folioSettlementFailedIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(FolioSettlementFailed.class))
                .contains(new MessageType(new QualifiedName("hotel", "FolioSettlementFailed")));
    }

    @Test
    void folioSentIsStoredUnderItsPinnedName() {
        assertThat(resolver.resolve(FolioSent.class))
                .contains(new MessageType(new QualifiedName("hotel", "FolioSent")));
    }

    /**
     * The constant the criteria builders reference must be the same name the resolver reports,
     * or commands would query for a type that is never written.
     */
    @Test
    void thePinnedConstantMatchesWhatIsActuallyStored() {
        assertThat(resolver.resolve(Registered.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(Registered.TYPE);
        assertThat(resolver.resolve(RoomAdded.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(RoomAdded.TYPE);
        assertThat(resolver.resolve(AvailabilityRolled.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(AvailabilityRolled.TYPE);
        assertThat(resolver.resolve(RoomBooked.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(RoomBooked.TYPE);
        assertThat(resolver.resolve(CheckedOut.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(CheckedOut.TYPE);
        assertThat(resolver.resolve(BookingWindowExtended.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(BookingWindowExtended.TYPE);
        assertThat(resolver.resolve(CheckedIn.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(CheckedIn.TYPE);
        assertThat(resolver.resolve(RoomReadied.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(RoomReadied.TYPE);
        assertThat(resolver.resolve(GuestLeftHotel.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(GuestLeftHotel.TYPE);
        assertThat(resolver.resolve(GuestArrivedAtHotel.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(GuestArrivedAtHotel.TYPE);
        assertThat(resolver.resolve(FolioSettled.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(FolioSettled.TYPE);
        assertThat(resolver.resolve(FolioSettlementFailed.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(FolioSettlementFailed.TYPE);
        assertThat(resolver.resolve(FolioSent.class))
                .get()
                .extracting(MessageType::qualifiedName)
                .isEqualTo(FolioSent.TYPE);
    }

    /**
     * Guards the actual regression: the stored name must not track the Java package. If this
     * fails, someone moved the event and dropped its annotation.
     */
    @Test
    void theStoredNameIsIndependentOfTheJavaPackage() {
        assertThat(Registered.TYPE.fullName())
                .isEqualTo("hotel.Registered")
                .isNotEqualTo(Registered.class.getName());
        assertThat(RoomAdded.TYPE.fullName())
                .isEqualTo("hotel.RoomAdded")
                .isNotEqualTo(RoomAdded.class.getName());
        assertThat(AvailabilityRolled.TYPE.fullName())
                .isEqualTo("hotel.AvailabilityRolled")
                .isNotEqualTo(AvailabilityRolled.class.getName());
        assertThat(RoomBooked.TYPE.fullName())
                .isEqualTo("hotel.RoomBooked")
                .isNotEqualTo(RoomBooked.class.getName());
        assertThat(CheckedOut.TYPE.fullName())
                .isEqualTo("hotel.CheckedOut")
                .isNotEqualTo(CheckedOut.class.getName());
        assertThat(BookingWindowExtended.TYPE.fullName())
                .isEqualTo("hotel.BookingWindowExtended")
                .isNotEqualTo(BookingWindowExtended.class.getName());
        assertThat(CheckedIn.TYPE.fullName())
                .isEqualTo("hotel.CheckedIn")
                .isNotEqualTo(CheckedIn.class.getName());
        assertThat(RoomReadied.TYPE.fullName())
                .isEqualTo("hotel.RoomReadied")
                .isNotEqualTo(RoomReadied.class.getName());
        assertThat(GuestLeftHotel.TYPE.fullName())
                .isEqualTo("hotel.GuestLeftHotel")
                .isNotEqualTo(GuestLeftHotel.class.getName());
        assertThat(GuestArrivedAtHotel.TYPE.fullName())
                .isEqualTo("hotel.GuestArrivedAtHotel")
                .isNotEqualTo(GuestArrivedAtHotel.class.getName());
        assertThat(FolioSettled.TYPE.fullName())
                .isEqualTo("hotel.FolioSettled")
                .isNotEqualTo(FolioSettled.class.getName());
        assertThat(FolioSettlementFailed.TYPE.fullName())
                .isEqualTo("hotel.FolioSettlementFailed")
                .isNotEqualTo(FolioSettlementFailed.class.getName());
        assertThat(FolioSent.TYPE.fullName())
                .isEqualTo("hotel.FolioSent")
                .isNotEqualTo(FolioSent.class.getName());
    }
}
