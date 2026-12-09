package com.hotel.core.hotelproximitytranslator;

/**
 * The hotel's grounds: a rectangle of latitude and longitude, edges included. Fixed in
 * configuration; {@link #MODEL} is the one the model states.
 */
public record HotelGrounds(double minLatitude, double maxLatitude, double minLongitude, double maxLongitude) {

    /** Latitude 47.6200 to 47.6210, longitude -122.3500 to -122.3480. */
    public static final HotelGrounds MODEL = new HotelGrounds(47.6200, 47.6210, -122.3500, -122.3480);

    public HotelGrounds {
        if (minLatitude > maxLatitude || minLongitude > maxLongitude) {
            throw new IllegalArgumentException("The hotel's grounds must have their minimums below their maximums");
        }
    }

    /** True when the position is inside the rectangle, edges included. */
    public boolean contains(double latitude, double longitude) {
        return latitude >= minLatitude && latitude <= maxLatitude
                && longitude >= minLongitude && longitude <= maxLongitude;
    }
}
