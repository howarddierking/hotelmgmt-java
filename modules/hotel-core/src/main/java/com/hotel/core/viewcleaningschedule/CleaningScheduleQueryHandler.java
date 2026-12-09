package com.hotel.core.viewcleaningschedule;

import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

/** Answers the Maintenance UI from the Cleaning Schedule read model. */
record CleaningScheduleQueryHandler(CleaningScheduleRepository repository) {

    @QueryHandler
    ListCleaningSchedule.Result handle(ListCleaningSchedule query) {
        return new ListCleaningSchedule.Result(repository.all());
    }
}
