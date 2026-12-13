package io.github.asturis.ersystem;

import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.util.*;
import java.util.function.*;
import java.time.LocalDateTime;

final class DirectoryViews extends TableViews {
    private final ReservationService service;
    private final Forms forms;

    DirectoryViews(Stage stage, ReservationService service, FxJobs jobs) {
        super(stage, jobs);
        this.service = service;
        forms = new Forms(stage, service, jobs, this::refresh);
    }

    void events(VBox body, boolean admin) {
        var t = TableViews.<Event>table();
        column(t, "Event", 170, e -> e.data().title());
        column(t, "Type", 93, e -> e.kind().name());
        column(t, "When", 204, e -> when(e));
        column(t, "Venue", 104, e -> e.data().venue());
        column(t, "Speaker", 137, e -> e.data().speaker().name());
        column(t, "Seats left", 85, e -> e.available() == 0 ? "Full" : e.available() + " / " + e.data().capacity());
        column(t, "Standard", 85, e -> Event.money(e.data().cents()));
        List<Button> actions = admin ? List.of(
                selected(t, "Delete", "danger", e -> confirm("Delete " + e.data().title() + "?", () -> service.schedule.delete(e))),
                selected(t, "Edit event", "secondary", forms::event),
                button("+ Add event", "primary", () -> forms.event(null)))
                : List.of(selected(t, "Reserve a seat", "primary", forms::reserve));
        var options = new ArrayList<String>();
        if (service.accounts.current().administrator() || !admin) {
            options.add("All types");
            for (var kind : Event.Kind.values()) options.add(kind.name());
        } else options.add(service.accounts.current().scope().name());
        options.add("Seats available");
        list(body, t, service.schedule::events, "Search events, venues or speakers",
                e -> e.data().title() + " " + e.data().venue() + " " + e.data().speaker(),
                options,
                (e, f) -> (admin || e.data().start().isAfter(LocalDateTime.now())) &&
                        (f.equals("All types") || f.equals(e.kind().name()) ||
                                f.equals("Seats available") && e.available() > 0 && e.data().start().isAfter(LocalDateTime.now())),
                actions.toArray(Button[]::new));
    }

    void accounts(VBox body) {
        var t = TableViews.<User>table();
        column(t, "Name", 170, User::name);
        column(t, "Email", 230, User::email);
        column(t, "Login", 160, u -> u.login() == null ? u.email() : u.login());
        column(t, "Role", 135, u -> u.role().name());
        column(t, "Assignment", 130, u -> u.scope() == null ? "—" : u.scope().name());
        list(body, t, service.accounts::accounts, "Search by name or email", u -> u.name() + " " + u.email() + " " + u.login(),
                List.of("All roles", "Participant", "Manager", "Administrator"),
                (u, f) -> f.equals("All roles") || u.role().name().equals(f),
                selected(t, "Delete", "danger", u -> confirm("Delete " + u.name() + "?", () -> service.accounts.delete(u))),
                selected(t, "Edit account", "secondary", u -> {
                    if (u.administrator()) throw new AccessDenied("The administrator account is protected.");
                    forms.account(u, null);
                }), button("+ Add account", "primary", () -> forms.account(null, null)));
    }

    void speakers(VBox body, List<Event> program) {
        var t = TableViews.<Speaker>table();
        column(t, "Speaker or performer", 400, Speaker::name);
        column(t, "Scheduled events", 400, s -> program.stream().filter(e -> e.data().speaker().id() == s.id())
                .map(e -> e.data().title()).collect(java.util.stream.Collectors.joining(", ")));
        list(body, t, service.schedule::speakers, "Search by name", Speaker::name, List.of("All"), (s, f) -> true,
                selected(t, "Delete", "danger", s -> confirm("Delete " + s + "?", () -> service.schedule.delete(s))),
                selected(t, "Edit speaker", "secondary", forms::speaker),
                button("+ Add speaker", "primary", () -> forms.speaker(null)));
    }

    void bookings(VBox body, boolean admin) {
        var t = TableViews.<Booking>table();
        column(t, "Reference", 100, Booking::reference);
        column(t, "Event", 155, b -> b.event().data().title());
        column(t, "When", 204, b -> when(b.event()));
        if (admin) {
            column(t, "Participant", 117, b -> b.participant().name());
            column(t, "Email", 170, b -> b.participant().email());
        } else column(t, "Venue", 140, b -> b.event().data().venue());
        column(t, "Ticket", 90, b -> b.ticket().name());
        column(t, "Price", 80, b -> Event.money(b.cents()));
        list(body, t, service.bookings::bookings, admin ? "Search by reference, event or participant" : "Search by reference or event",
                b -> b.reference() + " " + b.event().data().title() + " " + b.participant().name() + " " + b.participant().email(),
                List.of("All tickets", "Standard", "Student"), (b, f) -> f.equals("All tickets") || f.equals(b.ticket().name()),
                selected(t, "Cancel booking", "danger", b -> confirm("Cancel " + b.reference() + "?", () -> service.bookings.cancel(b))));
    }

}
