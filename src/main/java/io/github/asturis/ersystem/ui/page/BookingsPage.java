package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.model.Booking;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Money;
import io.github.asturis.ersystem.ui.Ui;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.Arrays;
import java.util.List;
import javafx.scene.control.Button;

/** Staff see the roster of the events they manage; participants see their own tickets. */
public final class BookingsPage extends ListPage<Booking> {
    private static final String ALL = "All tickets";

    private final boolean staff;

    public BookingsPage(UiContext ui) {
        super(ui);
        staff = ui.services().accounts.current().staff();
    }

    @Override public String description() {
        return staff ? "Look up a participant or check a ticket reference." : "Your confirmed tickets and reservation details.";
    }

    @Override protected void defineColumns() {
        column("Reference", 100, Booking::reference);
        column("Event", 155, b -> b.event().title());
        column("When", 204, b -> Ui.when(b.event()));
        if (staff) {
            column("Participant", 120, b -> b.participant().name());
            column("Email", 170, b -> b.participant().email());
        } else {
            column("Venue", 140, b -> b.event().details().venue().name());
        }
        tagColumn("Ticket", 90, b -> b.ticket().toString());
        column("Price", 80, b -> Money.format(b.cents()));
    }

    @Override protected String searchPrompt() {
        return staff ? "Search by reference, event or participant" : "Search by reference or event";
    }

    @Override protected List<String> filterOptions() {
        return List.of(ALL, Event.Ticket.STANDARD.toString(), Event.Ticket.STUDENT.toString());
    }

    @Override protected List<Booking> load(String text, String filter) {
        var ticket = Arrays.stream(Event.Ticket.values()).filter(t -> t.toString().equals(filter)).findFirst().orElse(null);
        return ui.services().bookings.find(text, ticket);
    }

    @Override protected List<Button> rowActions() {
        return List.of(forSelected("Cancel booking", "danger",
                b -> confirm("Cancel " + b.reference() + "?", () -> ui.services().bookings.cancel(b))));
    }
}
