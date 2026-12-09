package com.hotel.core.sendfolio;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.FolioSent;
import com.hotel.core.events.FolioSettled;
import com.hotel.core.services.EmailGateway;
import com.hotel.core.services.StubEmailGateway;
import com.hotel.core.trackfolio.Folio;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.CHECK_IN;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.EMAIL;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.MONEY;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.now;
import static com.hotel.core.Synthetic.refusedWith;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The send-folio slice, transcribed from the event model. The Folio Mailer's cases run its pass
 * over Folio rows against the stub email gateway, whose replies are the model's
 * {@code response["Send Email"]} (TR-6); the command's cases run in a fixture.
 */
class SendFolioTest {

    private static final String ADA = "ada@example.com";
    private static final Instant NOW = INSTANT;

    private final StubEmailGateway gateway = new StubEmailGateway();
    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(c -> SendFolioConfiguration.configure(
                c.componentRegistry(r -> r.registerComponent(EmailGateway.class, cfg -> gateway)),
                now(NOW.toString())));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    // ---------------------------------------------------------------- the Folio Mailer

    @Test
    void emailsASettledFolioAndRecordsIt() {
        gateway.respondToSendEmail(new EmailGateway.SendEmail.Reply(true, "msg-001"));

        assertThat(FolioMailer.send(List.of(adasSettledFolio()), gateway))
                .containsExactly(new RecordFolioSent(BK_001, ADA, "msg-001"));
        assertThat(gateway.requests).singleElement().satisfies(email -> {
            assertThat(email.to()).isEqualTo(ADA);
            assertThat(email.idempotencyKey()).isEqualTo(BK_001);
            assertThat(email.body()).contains("Ada Lovelace", "101", "2026-09-10", "2026-09-12",
                    "360.00", "270.00", "90.00");
        });
    }

    @Test
    void recordsNothingWhenTheEmailGatewayDoesntAcceptTheMessage() {
        gateway.respondToSendEmail(new EmailGateway.SendEmail.Reply(false, null));

        assertThat(FolioMailer.send(List.of(adasSettledFolio()), gateway)).isEmpty();
    }

    @Test
    void leavesAFolioThatHasBeenSent() {
        assertThat(FolioMailer.send(List.of(folio(Folio.Status.SENT)), gateway)).isEmpty();
        assertThat(gateway.requests).isEmpty();
    }

    @Test
    void leavesAFolioWhoseSettlementFailed() {
        assertThat(FolioMailer.send(List.of(folio(Folio.Status.SETTLEMENT_FAILED)), gateway)).isEmpty();
        assertThat(gateway.requests).isEmpty();
    }

    // ---------------------------------------------------------------- the command

    @Test
    void recordsThatTheFolioWasSent() {
        fixture.given()
               .event(settled())
               .when()
               .command(new RecordFolioSent(BK_001, ADA, "msg-001"))
               .then()
               .success()
               .events(new FolioSent(BK_001, ADA, "msg-001", NOW));
    }

    @Test
    void doesNothingForAFolioAlreadyRecordedAsSent() {
        fixture.given()
               .event(settled()).event(new FolioSent(BK_001, ADA, "msg-001", INSTANT))
               .when()
               .command(new RecordFolioSent(BK_001, ADA, "msg-001"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void refusesAFolioThatHasntBeenSettled() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new RecordFolioSent(BK_001, ADA, "msg-001"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("folio-not-settled"));
    }

    // ---------------------------------------------------------------- binding guards

    /** A guest whose name never reached the folio is still greeted. */
    @Test
    void greetsAGuestWithNoNameOnTheFolio() {
        assertThat(FolioEmail.of(folio(Folio.Status.SETTLED)).body()).startsWith("Dear Guest,");
    }

    /** An accepted reply with no message id records nothing: there is no id to record. */
    @Test
    void recordsNothingForAnAcceptedReplyWithNoMessageId() {
        gateway.respondToSendEmail(new EmailGateway.SendEmail.Reply(true, null));

        assertThat(FolioMailer.send(List.of(adasSettledFolio()), gateway)).isEmpty();
    }

    @Test
    void rejectsARecordWithNoMessageId() {
        assertThatThrownBy(() -> new RecordFolioSent(BK_001, ADA, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("messageId");
    }

    @Test
    void rejectsARecordWithNoEmail() {
        assertThatThrownBy(() -> new RecordFolioSent(BK_001, null, "msg-001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsARecordWithNoBookingId() {
        assertThatThrownBy(() -> new RecordFolioSent(null, ADA, "msg-001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    private static FolioSettled settled() {
        return new FolioSettled(BK_001, 1, money("360.00"), MONEY, MONEY, MONEY, INSTANT);
    }

    private static Folio adasSettledFolio() {
        return new Folio(BK_001, ADA, "Ada Lovelace", 101, date("2026-09-10"), date("2026-09-12"), MONEY, 2,
                money("360.00"), MONEY, money("270.00"), money("90.00"), Folio.Status.SETTLED);
    }

    private static Folio folio(String status) {
        return new Folio(BK_001, EMAIL, null, ROOM, CHECK_IN, CHECK_OUT, MONEY, 1, MONEY, MONEY, null, null, status);
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
