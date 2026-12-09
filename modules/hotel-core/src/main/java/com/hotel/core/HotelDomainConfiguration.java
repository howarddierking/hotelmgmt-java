package com.hotel.core;

import com.hotel.core.addroom.AddRoomConfiguration;
import com.hotel.core.bookroom.BookRoomConfiguration;
import com.hotel.core.checkin.CheckInConfiguration;
import com.hotel.core.checkout.CheckOutConfiguration;
import com.hotel.core.checkoutautomation.CheckOutAutomationConfiguration;
import com.hotel.core.extendbookingwindow.ExtendBookingWindowConfiguration;
import com.hotel.core.hotelproximitytranslator.HotelGrounds;
import com.hotel.core.hotelproximitytranslator.HotelProximityTranslatorConfiguration;
import com.hotel.core.readyroom.ReadyRoomConfiguration;
import com.hotel.core.register.RegisterConfiguration;
import com.hotel.core.shared.ConflictRetry;
import com.hotel.core.rollavailability.RollAvailabilityConfiguration;
import com.hotel.core.sendfolio.SendFolioConfiguration;
import com.hotel.core.settlefolio.SettleFolioConfiguration;
import com.hotel.core.shared.ModelSlice;
import com.hotel.core.trackavailabilityhorizon.TrackAvailabilityHorizonConfiguration;
import com.hotel.core.trackbookingwindow.TrackBookingWindowConfiguration;
import com.hotel.core.trackfolio.TrackFolioConfiguration;
import com.hotel.core.trackguestpresence.TrackGuestPresenceConfiguration;
import com.hotel.core.viewbookinglookup.ViewBookingLookupConfiguration;
import com.hotel.core.viewcleaningschedule.ViewCleaningScheduleConfiguration;
import com.hotel.core.viewroomavailability.ViewRoomAvailabilityConfiguration;
import com.hotel.core.viewroominventory.ViewRoomInventoryConfiguration;
import com.hotel.core.viewsalesreport.ViewSalesReportConfiguration;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Single entry point the composition root calls to register the entire domain.
 *
 * <p>One line per slice, in a flat list. There is deliberately no intermediate grouping by
 * entity or capability: with Dynamic Consistency Boundaries a slice is not "part of" any
 * entity — it picks whatever boundary its own decision needs — so grouping slices under a
 * thing would assert a relationship the model does not have.
 *
 * <p>This list growing long is fine, and is a more honest picture of the system than a
 * shallow tree of aggregates would be. Order does not matter; each slice registers itself
 * independently.
 */
public final class HotelDomainConfiguration {

    /**
     * @param clock   the hotel's clock, in its own time zone. Every slice that reads the time or
     *                today's date gets this one, so they all agree on what day it is.
     * @param grounds the hotel's grounds, which say whether a guest's position is at the hotel
     */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock, HotelGrounds grounds) {
        configurer = ConflictRetry.configure(configurer);
        configurer = RegisterConfiguration.configure(configurer);
        configurer = AddRoomConfiguration.configure(configurer);
        configurer = ViewRoomAvailabilityConfiguration.configure(configurer, clock);
        configurer = BookRoomConfiguration.configure(configurer, clock, UUID::randomUUID);
        configurer = ViewRoomInventoryConfiguration.configure(configurer);
        configurer = ExtendBookingWindowConfiguration.configure(configurer);
        configurer = TrackBookingWindowConfiguration.configure(configurer);
        configurer = TrackAvailabilityHorizonConfiguration.configure(configurer);
        configurer = RollAvailabilityConfiguration.configure(configurer, clock);
        configurer = CheckInConfiguration.configure(configurer, clock);
        configurer = ViewBookingLookupConfiguration.configure(configurer);
        configurer = ViewCleaningScheduleConfiguration.configure(configurer);
        configurer = ReadyRoomConfiguration.configure(configurer, clock);
        configurer = CheckOutConfiguration.configure(configurer, clock);
        configurer = HotelProximityTranslatorConfiguration.configure(configurer, grounds);
        configurer = TrackGuestPresenceConfiguration.configure(configurer, clock);
        configurer = CheckOutAutomationConfiguration.configure(configurer, clock);
        configurer = TrackFolioConfiguration.configure(configurer);
        configurer = SettleFolioConfiguration.configure(configurer, clock);
        configurer = SendFolioConfiguration.configure(configurer, clock);
        configurer = ViewSalesReportConfiguration.configure(configurer);
        return configurer;
    }

    /** Every slice registered above, for telemetry to name its work after (INV-10). Keep the two lists in step. */
    public static List<ModelSlice> slices() {
        return List.of(
                RegisterConfiguration.SLICE,
                AddRoomConfiguration.SLICE,
                ViewRoomAvailabilityConfiguration.SLICE,
                BookRoomConfiguration.SLICE,
                ViewRoomInventoryConfiguration.SLICE,
                ExtendBookingWindowConfiguration.SLICE,
                TrackBookingWindowConfiguration.SLICE,
                TrackAvailabilityHorizonConfiguration.SLICE,
                RollAvailabilityConfiguration.SLICE,
                CheckInConfiguration.SLICE,
                ViewBookingLookupConfiguration.SLICE,
                ViewCleaningScheduleConfiguration.SLICE,
                ReadyRoomConfiguration.SLICE,
                CheckOutConfiguration.SLICE,
                HotelProximityTranslatorConfiguration.SLICE,
                TrackGuestPresenceConfiguration.SLICE,
                CheckOutAutomationConfiguration.SLICE,
                TrackFolioConfiguration.SLICE,
                SettleFolioConfiguration.SLICE,
                SendFolioConfiguration.SLICE,
                ViewSalesReportConfiguration.SLICE);
    }

    private HotelDomainConfiguration() {
    }
}
