package com.hotel.core;

import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.test.fixture.AxonTestFixture;

import java.util.function.UnaryOperator;

/**
 * Builds a fixture around a single slice, backed by Axon's in-memory event store.
 *
 * <p>Slice tests need no Docker and no Axon Server: the DCB consistency rules are enforced by
 * the framework's event-store contract, which the in-memory engine implements too. That is
 * what keeps these tests fast enough to run on every save.
 */
public final class HotelTestFixture {

    public static AxonTestFixture slice(UnaryOperator<EventSourcingConfigurer> sliceConfiguration) {
        return AxonTestFixture.with(sliceConfiguration.apply(EventSourcingConfigurer.create()));
    }

    private HotelTestFixture() {
    }
}
