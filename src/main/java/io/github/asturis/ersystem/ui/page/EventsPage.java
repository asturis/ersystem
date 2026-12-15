package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Money;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.ui.Ui;
import io.github.asturis.ersystem.ui.UiContext;
import io.github.asturis.ersystem.ui.dialog.EventDialog;
import io.github.asturis.ersystem.ui.dialog.ReservationDialog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javafx.scene.control.Button;

/** The programme. Participants reserve seats here; staff schedule and edit the events they manage. */
public final class EventsPage extends ListPage<Event> {
    static final String ALL = "All types";
    static final String AVAILABLE = "Seats available";

    private final User user;

    public EventsPage(UiContext ui) {
        super(ui);
        user = ui.services().accounts.current();
    }

    @Override public String description() {
        return user.staff() ? "Schedule events and manage seat limits." : "Choose an upcoming event to reserve a seat.";
    }

    @Override protected void defineColumns() {
        column("Event", 170, Event::title);
        tagColumn("Type", 93, e -> e.kind().toString());
        column("When", 204, Ui::when);
        column("Venue", 110, e -> e.details().venue().name());
        column("Speaker", 137, e -> e.details().speaker().name());
        column("Seats left", 85, e -> e.available() == 0 ? "Full" : e.available() + " / " + e.details().capacity());
        column("Standard", 85, e -> Money.format(e.details().cents()));
    }

    @Override protected String searchPrompt() { return "Search events, venues or speakers"; }

    @Override protected List<String> filterOptions() {
        var options = new ArrayList<String>();
        var kinds = Arrays.stream(Event.Kind.values()).filter(k -> !user.staff() || user.manages(k)).toList();
        if (kinds.size() > 1) options.add(ALL);
        kinds.forEach(kind -> options.add(kind.toString()));
        options.add(AVAILABLE);
        return options;
    }

    @Override protected List<Event> load(String text, String filter) {
        var kind = Arrays.stream(Event.Kind.values()).filter(k -> k.toString().equals(filter)).findFirst().orElse(null);
        return ui.services().events.find(text, kind, AVAILABLE.equals(filter));
    }

    @Override protected List<Button> toolbarActions() {
        return user.staff() ? List.of(button("+ Add event", "primary", () -> EventDialog.open(ui, null, this::reload)))
                : List.of();
    }

    @Override protected List<Button> rowActions() {
        if (!user.staff())
            return List.of(forSelected("Reserve a seat", "primary", e -> new ReservationDialog(ui, e).open(this::reload)));
        return List.of(
                forSelected("Delete", "danger", e -> confirm("Delete " + e.title() + "?", () -> ui.services().events.delete(e))),
                forSelected("Edit event", "secondary", e -> EventDialog.open(ui, e, this::reload)));
    }
}
