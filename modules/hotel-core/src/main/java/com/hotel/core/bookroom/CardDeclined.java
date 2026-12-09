package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The payment gateway would not place the authorization hold on the card. Checked last, so the gateway is only asked about a booking that is otherwise valid. */
public class CardDeclined extends DomainRuleViolatedException {

    public CardDeclined() {
        super("card-declined", "The card was declined", RuleViolation.DecidedFrom.SERVICE);
    }
}
