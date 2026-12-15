package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Venue;
import io.github.asturis.ersystem.ui.UiContext;
import io.github.asturis.ersystem.ui.dialog.VenueDialog;
import java.util.List;
import java.util.stream.Collectors;
import javafx.scene.control.Button;

/** Administrator only: rooms and stages, their seats and the events they host. */
public final class VenuesPage extends ListPage<VenuesPage.Row> {
    /** A venue and the titles of the events held there. */
    public record Row(Venue venue, String events) {}

    public VenuesPage(UiContext ui) { super(ui); }

    @Override public String description() { return "Manage rooms and stages. Seats limit the capacity of each event."; }

    @Override protected void defineColumns() {
        column("Venue", 260, row -> row.venue().name());
        column("Seats", 100, row -> String.valueOf(row.venue().seats()));
        column("Scheduled events", 440, Row::events);
    }

    @Override protected String searchPrompt() { return "Search by name"; }

    @Override protected List<Row> load(String text, String filter) {
        var titles = ui.services().events.findAll().stream().collect(Collectors.groupingBy(
                e -> e.details().venue().id(), Collectors.mapping(Event::title, Collectors.joining(", "))));
        return ui.services().venues.find(text).stream()
                .map(v -> new Row(v, titles.getOrDefault(v.id(), ""))).toList();
    }

    @Override protected List<Button> toolbarActions() {
        return List.of(button("+ Add venue", "primary", () -> new VenueDialog(ui, null).open(this::reload)));
    }

    @Override protected List<Button> rowActions() {
        return List.of(
                forSelected("Delete", "danger", row -> confirm("Delete " + row.venue().name() + "?",
                        () -> ui.services().venues.delete(row.venue()))),
                forSelected("Edit venue", "secondary", row -> new VenueDialog(ui, row.venue()).open(this::reload)));
    }
}
