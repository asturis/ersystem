package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.model.BookingConfirmed;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Money;
import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.Ui;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;

/** Shows the price for the chosen ticket type and books the seat. */
public final class ReservationDialog extends FormDialog<BookingConfirmed> {
    private final Event event;
    private final ComboBox<Event.Ticket> ticket = new ComboBox<>();

    public ReservationDialog(UiContext ui, Event event) {
        super(ui);
        this.event = event;
    }

    @Override protected String title() { return "Reserve a seat"; }

    @Override protected String action() { return "Confirm reservation"; }

    @Override protected List<Node> fields() {
        ticket.getItems().setAll(Event.Ticket.values());
        ticket.setValue(Event.Ticket.STANDARD);
        var total = Ui.label(Money.format(event.price(Event.Ticket.STANDARD)), "heading");
        ticket.valueProperty().addListener((o, previous, selected) -> total.setText(Money.format(event.price(selected))));
        var d = event.details();
        return List.of(new Label(d.title() + "   /   " + d.speaker()), new Label(d.venue().name() + "  ·  " + Ui.when(event)),
                caption("Ticket type"), ticket, total);
    }

    @Override protected Callable<BookingConfirmed> prepare() {
        var selected = ticket.getValue();
        return () -> ui.services().bookings.reserve(event, selected);
    }

    @Override protected void succeeded(BookingConfirmed confirmation) {
        Dialogs.message(ui.stage(), "Reservation confirmed  ·  " + confirmation.reference(),
                confirmation.title() + "  ·  " + Money.format(confirmation.cents())
                        + "\nSuggested arrival  ·  " + Ui.date(confirmation.arrival())
                        + "\nFind your ticket in My bookings.");
    }
}
