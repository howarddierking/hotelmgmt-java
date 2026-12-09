package com.hotel.core.trackfolio;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

import static com.hotel.core.trackfolio.Folio.Status.BOOKED;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_IN;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_OUT;
import static com.hotel.core.trackfolio.Folio.Status.SENT;
import static com.hotel.core.trackfolio.Folio.Status.SETTLED;
import static com.hotel.core.trackfolio.Folio.Status.SETTLEMENT_FAILED;

/**
 * The port, held in a map: what a test needs, and the contract the Postgres adapter keeps. Each
 * change moves the status forward only from the statuses it names, so redelivery is harmless.
 */
public final class InMemoryFolioRepository implements FolioRepository {

    private final Map<UUID, Folio> folios = new ConcurrentHashMap<>();

    @Override
    public void open(Folio folio) {
        folios.putIfAbsent(folio.bookingId(), folio);
    }

    @Override
    public void recordCheckIn(UUID bookingId, String guestName) {
        move(bookingId, Set.of(BOOKED), f -> copy(f, guestName, f.nightsCharged(), f.totalCharges(),
                f.capturedAmount(), f.chargedAmount(), CHECKED_IN));
    }

    @Override
    public void recordCheckOut(UUID bookingId) {
        move(bookingId, Set.of(BOOKED, CHECKED_IN), f -> withStatus(f, CHECKED_OUT));
    }

    @Override
    public void recordSettled(UUID bookingId, int nightsCharged, BigDecimal totalCharges,
                              BigDecimal capturedAmount, BigDecimal chargedAmount) {
        move(bookingId, Set.of(CHECKED_OUT), f -> copy(f, f.guestName(), nightsCharged, totalCharges,
                capturedAmount, chargedAmount, SETTLED));
    }

    @Override
    public void recordSettlementFailed(UUID bookingId, BigDecimal capturedAmount) {
        move(bookingId, Set.of(CHECKED_OUT), f -> copy(f, f.guestName(), f.nightsCharged(), f.totalCharges(),
                capturedAmount, f.chargedAmount(), SETTLEMENT_FAILED));
    }

    @Override
    public void recordSent(UUID bookingId) {
        move(bookingId, Set.of(SETTLED), f -> withStatus(f, SENT));
    }

    @Override
    public List<Folio> withStatus(String status) {
        return folios.values().stream()
                     .filter(folio -> folio.status().equals(status))
                     .sorted(Comparator.comparing(Folio::checkOut).thenComparing(Folio::roomNumber))
                     .toList();
    }

    public Folio get(UUID bookingId) {
        return folios.get(bookingId);
    }

    private void move(UUID bookingId, Set<String> from, UnaryOperator<Folio> change) {
        folios.computeIfPresent(bookingId, (id, folio) -> from.contains(folio.status()) ? change.apply(folio) : folio);
    }

    private static Folio withStatus(Folio f, String status) {
        return copy(f, f.guestName(), f.nightsCharged(), f.totalCharges(), f.capturedAmount(), f.chargedAmount(), status);
    }

    private static Folio copy(Folio f, String guestName, int nights, BigDecimal total, BigDecimal captured,
                              BigDecimal charged, String status) {
        return new Folio(f.bookingId(), f.email(), guestName, f.roomNumber(), f.checkIn(), f.checkOut(),
                f.nightlyRate(), nights, total, f.holdAmount(), captured, charged, status);
    }
}
