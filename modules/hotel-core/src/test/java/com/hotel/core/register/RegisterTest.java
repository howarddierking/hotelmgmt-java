package com.hotel.core.register;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.Registered;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
               .command(new Register("Ada Lovelace", "ada@example.com", "correct horse battery staple"))
               .then()
               .success()
               .events(new Registered("Ada Lovelace", "ada@example.com"));
    }

    @Test
    void rejectsARegistrationWhoseEmailIsAlreadyRegistered() {
        fixture.given()
               .event(new Registered("Ada Lovelace", "ada@example.com"))
               .when()
               .command(new Register("Ada Lovelace", "ada@example.com", "correct horse battery staple"))
               .then()
               .exceptionSatisfies(exception -> assertThat(exception)
                       .hasMessageContaining("A guest cannot be registered more than once"));
    }

    // Commands are total: every declared field carries a value. One test per field, because
    // the gate is uniform and mechanical — exactly what a generator should own. These assert
    // IllegalArgumentException, not a domain exception: a null field is a programming error,
    // not a refused business rule, and must never surface as a 409 or 422.

    @Test
    void rejectsARegistrationWithNoName() {
        assertThatThrownBy(() -> new Register(null, "ada@example.com", "correct horse battery staple"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
    }

    @Test
    void rejectsARegistrationWithNoEmail() {
        assertThatThrownBy(() -> new Register("Ada Lovelace", null, "correct horse battery staple"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsARegistrationWithNoPassword() {
        assertThatThrownBy(() -> new Register("Ada Lovelace", "ada@example.com", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password");
    }

    @Test
    void rejectsARegistrationWhoseFieldsAreOnlyWhitespace() {
        assertThatThrownBy(() -> new Register("Ada Lovelace", "   ", "correct horse battery staple"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }
}
