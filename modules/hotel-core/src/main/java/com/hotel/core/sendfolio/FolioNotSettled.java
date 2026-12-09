package com.hotel.core.sendfolio;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The folio hasn't been settled, so there is nothing to send. */
public class FolioNotSettled extends DomainRuleViolatedException {

    public FolioNotSettled() {
        super("folio-not-settled", "This folio has not been settled", RuleViolation.DecidedFrom.HISTORY);
    }
}
