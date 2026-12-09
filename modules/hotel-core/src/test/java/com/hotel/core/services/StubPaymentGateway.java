package com.hotel.core.services;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * The payment gateway as a slice test states it (TR-6): each reply is a model test's
 * {@code response["…"]} given, queued per call, and a call the test gave no response for fails the
 * test. A test with no response is one where the call is never made.
 *
 * <p>Every request is recorded, so a test can assert on what was sent, such as the amount of a hold.
 */
public final class StubPaymentGateway implements PaymentGateway {

    private final Deque<AuthorizeHold.Reply> authorizeHold = new ArrayDeque<>();
    private final Deque<VoidHold.Reply> voidHold = new ArrayDeque<>();
    private final Deque<CaptureHold.Reply> captureHold = new ArrayDeque<>();
    private final Deque<ChargeCard.Reply> chargeCard = new ArrayDeque<>();

    public final List<AuthorizeHold> authorizeHoldRequests = new ArrayList<>();
    public final List<VoidHold> voidHoldRequests = new ArrayList<>();
    public final List<CaptureHold> captureHoldRequests = new ArrayList<>();
    public final List<ChargeCard> chargeCardRequests = new ArrayList<>();

    /** Runs inside the next Authorize Hold call, before it replies. A test uses it to race the booking. */
    private Consumer<AuthorizeHold> duringAuthorizeHold = request -> { };

    public StubPaymentGateway respondToAuthorizeHold(AuthorizeHold.Reply reply) {
        authorizeHold.add(reply);
        return this;
    }

    public StubPaymentGateway respondToVoidHold(VoidHold.Reply reply) {
        voidHold.add(reply);
        return this;
    }

    public StubPaymentGateway respondToCaptureHold(CaptureHold.Reply reply) {
        captureHold.add(reply);
        return this;
    }

    public StubPaymentGateway respondToChargeCard(ChargeCard.Reply reply) {
        chargeCard.add(reply);
        return this;
    }

    public StubPaymentGateway duringAuthorizeHold(Consumer<AuthorizeHold> action) {
        this.duringAuthorizeHold = action;
        return this;
    }

    @Override
    public AuthorizeHold.Reply authorizeHold(AuthorizeHold request) {
        authorizeHoldRequests.add(request);
        Consumer<AuthorizeHold> action = duringAuthorizeHold;
        duringAuthorizeHold = r -> { };
        action.accept(request);
        return next(authorizeHold, "Authorize Hold");
    }

    @Override
    public VoidHold.Reply voidHold(VoidHold request) {
        voidHoldRequests.add(request);
        return next(voidHold, "Void Hold");
    }

    @Override
    public CaptureHold.Reply captureHold(CaptureHold request) {
        captureHoldRequests.add(request);
        return next(captureHold, "Capture Hold");
    }

    @Override
    public ChargeCard.Reply chargeCard(ChargeCard request) {
        chargeCardRequests.add(request);
        return next(chargeCard, "Charge Card");
    }

    private static <R> R next(Deque<R> replies, String call) {
        R reply = replies.poll();
        if (reply == null) {
            throw new AssertionError("The test gave no response[\"" + call + "\"], so the slice must not call it (TR-6)");
        }
        return reply;
    }
}
