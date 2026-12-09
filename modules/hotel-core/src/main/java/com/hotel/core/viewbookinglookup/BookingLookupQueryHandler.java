package com.hotel.core.viewbookinglookup;

import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

/** Answers the Check-in Screen from the Booking Lookup read model. */
record BookingLookupQueryHandler(BookingLookupRepository repository) {

    @QueryHandler
    LookUpBookingRoom.Result handle(LookUpBookingRoom query) {
        var room = repository.roomOf(query.bookingId());
        return new LookUpBookingRoom.Result(room.isPresent() ? room.getAsInt() : null);
    }
}
