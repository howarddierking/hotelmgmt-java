package com.hotel.core.trackfolio;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Port for the Folio read model. Writes are idempotent by contract.
 *
 * <p>Each status change moves a folio forward only from the statuses named, so a redelivered event
 * never takes a folio back to an earlier status. A row that isn't there is left absent.
 *
 * <p>Read directly by the Folio Settler and the Folio Mailer: the model draws this read model into
 * both automations, and this port is that edge.
 */
public interface FolioRepository {

    /** Adds the folio, at {@code Booked}, unless the booking already has one. */
    void open(Folio folio);

    /** Records the guest's name and moves {@code Booked} to {@code Checked in}. */
    void recordCheckIn(UUID bookingId, String guestName);

    /** Moves {@code Booked} or {@code Checked in} to {@code Checked out}. */
    void recordCheckOut(UUID bookingId);

    /** Replaces the charges with the settled ones and moves {@code Checked out} to {@code Settled}. */
    void recordSettled(UUID bookingId, int nightsCharged, BigDecimal totalCharges,
                       BigDecimal capturedAmount, BigDecimal chargedAmount);

    /** Records what was captured and moves {@code Checked out} to {@code Settlement failed}. */
    void recordSettlementFailed(UUID bookingId, BigDecimal capturedAmount);

    /** Moves {@code Settled} to {@code Sent}. */
    void recordSent(UUID bookingId);

    /** Every folio at this status, by booking id. */
    List<Folio> withStatus(String status);
}
