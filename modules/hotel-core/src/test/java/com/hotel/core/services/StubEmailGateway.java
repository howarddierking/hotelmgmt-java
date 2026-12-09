package com.hotel.core.services;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The email gateway as a slice test states it (TR-6): replies are the model's
 * {@code response["Send Email"]} givens, and a send the test gave no response for fails the test.
 */
public final class StubEmailGateway implements EmailGateway {

    private final Deque<SendEmail.Reply> replies = new ArrayDeque<>();
    public final List<SendEmail> requests = new ArrayList<>();

    public StubEmailGateway respondToSendEmail(SendEmail.Reply reply) {
        replies.add(reply);
        return this;
    }

    @Override
    public SendEmail.Reply sendEmail(SendEmail request) {
        requests.add(request);
        SendEmail.Reply reply = replies.poll();
        if (reply == null) {
            throw new AssertionError("The test gave no response[\"Send Email\"], so the slice must not call it (TR-6)");
        }
        return reply;
    }
}
