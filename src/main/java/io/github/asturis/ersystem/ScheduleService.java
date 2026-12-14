package io.github.asturis.ersystem;

import java.util.List;

/** Enforces category assignments before reading or editing the programme. */
final class ScheduleService {
    private final AccountService accounts;
    private final ScheduleRepository schedule;

    ScheduleService(AccountService accounts, ScheduleRepository schedule) {
        this.accounts = accounts;
        this.schedule = schedule;
    }

    AttendanceReport report() {
        if (!accounts.signedIn().staff()) throw new AccessDenied("Staff access required.");
        return new AttendanceReport(events());
    }

    List<Event> events() {
        var user = accounts.signedIn();
        return schedule.events().stream().filter(e -> !user.staff() || user.manages(e.kind())).toList();
    }

    List<Speaker> speakers() {
        if (!accounts.signedIn().staff()) throw new AccessDenied("Staff access required.");
        return schedule.speakers();
    }

    void save(Speaker speaker) { accounts.requireAdmin(); schedule.save(speaker); }
    void delete(Speaker speaker) { accounts.requireAdmin(); schedule.delete(speaker); }

    private void requireManaged(Event event) {
        boolean existing = event.data().id() != 0;
        // An existing event must also be visible now, so changing its type cannot move it into scope.
        if (!accounts.signedIn().manages(event.kind())
                || existing && events().stream().noneMatch(e -> e.data().id() == event.data().id()))
            throw new AccessDenied("You cannot manage this event.");
    }

    void delete(Event event) {
        requireManaged(event);
        schedule.delete(event);
    }

    void save(Event event) {
        requireManaged(event);
        event.requireUpcoming();
        var requested = event.data();
        // Compare across all categories, without exposing other managers' events.
        for (Event existing : schedule.events()) {
            var other = existing.data();
            if (other.id() == requested.id() || !requested.overlaps(other)) continue;
            if (other.venue().equalsIgnoreCase(requested.venue()))
                throw new Conflict("The venue is occupied during that time.");
            if (other.speaker().id() == requested.speaker().id())
                throw new Conflict("The speaker is already presenting during that time.");
        }
        schedule.save(event);
    }
}
