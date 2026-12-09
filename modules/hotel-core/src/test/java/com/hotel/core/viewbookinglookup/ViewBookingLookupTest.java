package com.hotel.core.viewbookinglookup;

import org.junit.jupiter.api.Test;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.BK_404;
import static com.hotel.core.Synthetic.CHECK_IN;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.EMAIL;
import static com.hotel.core.Synthetic.booked;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The view-booking-lookup slice, transcribed from the event model. */
class ViewBookingLookupTest {

    private final InMemoryBookingLookupRepository repository = new InMemoryBookingLookupRepository();
    private final BookingLookupProjection projection = new BookingLookupProjection(repository);
    private final BookingLookupQueryHandler queries = new BookingLookupQueryHandler(repository);

    @Test
    void mapsABookingToItsRoom() {
        projection.on(booked(BK_001, 101, EMAIL, CHECK_IN, CHECK_OUT));

        assertThat(roomOf(BK_001)).isEqualTo(101);
    }

    @Test
    void mapsEachBookingSeparately() {
        projection.on(booked(BK_001, 101, EMAIL, CHECK_IN, CHECK_OUT));
        projection.on(booked(BK_002, 102, EMAIL, CHECK_IN, CHECK_OUT));

        assertThat(roomOf(BK_001)).isEqualTo(101);
        assertThat(roomOf(BK_002)).isEqualTo(102);
    }

    // ---------------------------------------------------------------- binding guards

    @Test
    void answersNoRoomForABookingItHasNeverSeen() {
        assertThat(roomOf(BK_404)).isNull();
    }

    @Test
    void isIdempotentUnderRedelivery() {
        var booking = booked(BK_001, 101, EMAIL, CHECK_IN, CHECK_OUT);
        projection.on(booking);
        projection.on(booking);

        assertThat(roomOf(BK_001)).isEqualTo(101);
    }

    @Test
    void rejectsALookupWithNoBookingId() {
        assertThatThrownBy(() -> new LookUpBookingRoom(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    private Integer roomOf(java.util.UUID bookingId) {
        return queries.handle(new LookUpBookingRoom(bookingId)).roomNumber();
    }
}
