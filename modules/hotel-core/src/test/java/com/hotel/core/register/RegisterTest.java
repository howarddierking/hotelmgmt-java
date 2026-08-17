package com.hotel.core.register;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.Registered;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The register slice, transcribed from the event model.
 *
 * <p>The given/when/then reads as the model does: given these facts, when this command, then
 * these new facts — or this refusal. Tests are written against events and commands only, never
 * against the internal {@code State} class, so changing how state is folded never breaks them.
 */
class RegisterTest {

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(RegisterConfiguration::configure);
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    @Test
    void registersANewGuestAndRecordsTheirNameAndEmail() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new Register("Ada Lovelace", "ada@example.com"))
               .then()
               .success()
               .events(new Registered("Ada Lovelace", "ada@example.com"));
    }

    @Test
    void rejectsARegistrationWhoseEmailIsAlreadyRegistered() {
        fixture.given()
               .event(new Registered("Ada Lovelace", "ada@example.com"))
               .when()
               .command(new Register("Ada Lovelace", "ada@example.com"))
               .then()
               .exceptionSatisfies(exception -> assertThat(exception)
                       .hasMessageContaining("A guest cannot be registered more than once"));
    }
}
