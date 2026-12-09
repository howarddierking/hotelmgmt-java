package com.hotel.core.settlefolio;

import java.util.UUID;

/** The boundary's identity: one booking's folio. */
record FolioToSettle(UUID bookingId) {
}
