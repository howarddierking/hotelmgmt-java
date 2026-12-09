package com.hotel.app;

import com.hotel.api.ApiSettings;
import com.hotel.app.schedule.ScheduleSettings;
import com.hotel.core.hotelproximitytranslator.HotelGrounds;
import com.hotel.integration.IntegrationSettings;
import com.hotel.persistence.DatabaseSettings;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * Application configuration, resolved once at startup.
 *
 * <p>Precedence is environment variable, then {@code application.properties}, then a default —
 * so the committed defaults describe the docker-compose stack and a deployment overrides them
 * without a rebuild.
 */
public record HotelSettings(
        AxonServerSettings axonServer,
        DatabaseSettings database,
        ApiSettings api,
        IntegrationSettings integration,
        ScheduleSettings schedule,
        HotelGrounds grounds
) {

    public record AxonServerSettings(String servers, String context) {
    }

    public static HotelSettings load() {
        Properties file = loadPropertiesFile();

        return new HotelSettings(
                new AxonServerSettings(
                        value(file, "axon.server.servers", "AXON_SERVER_SERVERS", "localhost:8124"),
                        value(file, "axon.server.context", "AXON_SERVER_CONTEXT", "default")
                ),
                new DatabaseSettings(
                        value(file, "database.url", "DATABASE_URL", "jdbc:postgresql://localhost:5432/hotel"),
                        value(file, "database.username", "DATABASE_USERNAME", "hotel"),
                        value(file, "database.password", "DATABASE_PASSWORD", "hotel"),
                        Integer.parseInt(value(file, "database.pool-size", "DATABASE_POOL_SIZE", "10"))
                ),
                new ApiSettings(
                        Integer.parseInt(value(file, "api.port", "API_PORT", "7070")),
                        splitCsv(value(file, "api.allowed-origins", "API_ALLOWED_ORIGINS", "http://localhost:5173"))
                ),
                new IntegrationSettings(
                        value(file, "kafka.bootstrap-servers", "KAFKA_BOOTSTRAP_SERVERS", "localhost:19092"),
                        value(file, "kafka.consumer-group", "KAFKA_CONSUMER_GROUP", "hotel-app")
                ),
                new ScheduleSettings(
                        ZoneId.of(value(file, "hotel.time-zone", "HOTEL_TIMEZONE", "UTC")),
                        Duration.parse(value(file, "automation.sweep-interval", "AUTOMATION_SWEEP_INTERVAL", "PT5S"))
                ),
                // The hotel's grounds. The defaults are the rectangle the model states.
                new HotelGrounds(
                        Double.parseDouble(value(file, "hotel.grounds.min-latitude", "HOTEL_GROUNDS_MIN_LATITUDE",
                                String.valueOf(HotelGrounds.MODEL.minLatitude()))),
                        Double.parseDouble(value(file, "hotel.grounds.max-latitude", "HOTEL_GROUNDS_MAX_LATITUDE",
                                String.valueOf(HotelGrounds.MODEL.maxLatitude()))),
                        Double.parseDouble(value(file, "hotel.grounds.min-longitude", "HOTEL_GROUNDS_MIN_LONGITUDE",
                                String.valueOf(HotelGrounds.MODEL.minLongitude()))),
                        Double.parseDouble(value(file, "hotel.grounds.max-longitude", "HOTEL_GROUNDS_MAX_LONGITUDE",
                                String.valueOf(HotelGrounds.MODEL.maxLongitude())))
                )
        );
    }

    private static String value(Properties file, String propertyKey, String envKey, String fallback) {
        String fromEnv = System.getenv(envKey);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return file.getProperty(propertyKey, fallback);
    }

    private static List<String> splitCsv(String raw) {
        return Arrays.stream(raw.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static Properties loadPropertiesFile() {
        var properties = new Properties();
        try (InputStream input = HotelSettings.class.getClassLoader()
                                                    .getResourceAsStream("application.properties")) {
            if (input != null) {
                properties.load(input);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read application.properties", e);
        }
        return properties;
    }
}
