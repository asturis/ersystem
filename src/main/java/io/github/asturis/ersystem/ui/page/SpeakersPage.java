package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Speaker;
import io.github.asturis.ersystem.ui.UiContext;
import io.github.asturis.ersystem.ui.dialog.SpeakerDialog;
import java.util.List;
import java.util.stream.Collectors;
import javafx.scene.control.Button;

/** Administrator only: presenters and performers with the events they appear in. */
public final class SpeakersPage extends ListPage<SpeakersPage.Row> {
    /** A speaker and the titles of their scheduled events. */
    public record Row(Speaker speaker, String events) {}

    public SpeakersPage(UiContext ui) { super(ui); }

    @Override public String description() { return "Manage speakers and performers for your events."; }

    @Override protected void defineColumns() {
        column("Speaker or performer", 400, row -> row.speaker().name());
        column("Scheduled events", 400, Row::events);
    }

    @Override protected String searchPrompt() { return "Search by name"; }

    @Override protected List<Row> load(String text, String filter) {
        var titles = ui.services().events.findAll().stream().collect(Collectors.groupingBy(
                e -> e.details().speaker().id(), Collectors.mapping(Event::title, Collectors.joining(", "))));
        return ui.services().speakers.find(text).stream()
                .map(s -> new Row(s, titles.getOrDefault(s.id(), ""))).toList();
    }

    @Override protected List<Button> toolbarActions() {
        return List.of(button("+ Add speaker", "primary", () -> new SpeakerDialog(ui, null).open(this::reload)));
    }

    @Override protected List<Button> rowActions() {
        return List.of(
                forSelected("Delete", "danger", row -> confirm("Delete " + row.speaker() + "?",
                        () -> ui.services().speakers.delete(row.speaker()))),
                forSelected("Edit speaker", "secondary", row -> new SpeakerDialog(ui, row.speaker()).open(this::reload)));
    }
}
