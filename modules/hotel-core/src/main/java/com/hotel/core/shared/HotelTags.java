package com.hotel.core.shared;

/**
 * The vocabulary of event tags used across the domain.
 *
 * <p>Tags are the mechanism behind Dynamic Consistency Boundaries: every event is written with
 * one or more {@code key -> value} tags, and a command handler declares the consistency boundary
 * it needs by selecting events whose tags match. There are no aggregates and no aggregate
 * identifiers — the boundary is assembled per operation.
 *
 * <p>Keep every tag key in this one place. A typo in a tag key silently produces an empty
 * consistency boundary, which is the most dangerous failure mode in a DCB system: the decision
 * still runs, it just runs blind.
 */
public final class HotelTags {

    /**
     * A guest's email address.
     *
     * <p>This is the hotel's natural identifier for a guest account — it is what the
     * {@code register} slice draws its boundary around to enforce one account per address.
     */
    public static final String EMAIL = "email";

    private HotelTags() {
    }
}
