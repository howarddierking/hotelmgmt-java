package com.hotel.integration.contracts;

import java.time.Instant;

/**
 * Version 1 of the external Position Updated contract: a guest's phone reporting where it is.
 *
 * <p>Distinct from the domain's {@code PositionUpdated} even though the fields match today, so the
 * outside world's contract and the model are free to change apart. Published to
 * {@link IntegrationTopics#POSITION_UPDATED_V1} as JSON, keyed by email.
 *
 * @param timestamp when the guest was seen, as an ISO-8601 instant, e.g. {@code 2026-09-11T14:30:00Z}
 */
public record PositionUpdatedV1(String email, Double latitude, Double longitude, Instant timestamp) {
}
