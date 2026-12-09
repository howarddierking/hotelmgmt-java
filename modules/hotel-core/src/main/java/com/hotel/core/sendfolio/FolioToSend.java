package com.hotel.core.sendfolio;

import java.util.UUID;

/** The boundary's identity: one booking's folio. */
record FolioToSend(UUID bookingId) {
}
