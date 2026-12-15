package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.repository.EventQuery;
import io.github.asturis.ersystem.repository.EventRepository;
import java.util.Set;

/** Builds the attendance report for the event types the staff member manages. */
public final class ReportService {
    private final AccountService accounts;
    private final EventRepository events;

    public ReportService(AccountService accounts, EventRepository events) {
        this.accounts = accounts;
        this.events = events;
    }

    /**
     * @param kind one event type, or null for every managed type
     * @param text words to find in the title, venue or speaker; blank for all
     */
    public AttendanceReport report(Event.Kind kind, String text) {
        var kinds = EventService.visibleKinds(accounts.requireStaff());
        if (kind != null) kinds.retainAll(Set.of(kind));
        return new AttendanceReport(events.find(new EventQuery(text, kinds, false)));
    }

    public AttendanceReport report() { return report(null, ""); }
}
