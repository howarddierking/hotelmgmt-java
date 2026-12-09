package com.hotel.core.settlefolio;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.util.UUID;

/** Settle a checked-out booking's folio with the payment gateway. Issued by the Folio Settler. */
public record SettleFolio(UUID bookingId) {

    public SettleFolio {
        bookingId = Require.present(bookingId, "bookingId");
    }

    @TargetEntityId
    private FolioToSettle targetFolio() {
        return new FolioToSettle(bookingId);
    }
}
