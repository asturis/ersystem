package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.model.Venue;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.control.TextField;

/** Adds or edits a venue and its number of seats. */
public final class VenueDialog extends FormDialog<Void> {
    private final Venue old;
    private final TextField name = new TextField();
    private final TextField seats = new TextField();

    /** @param old the venue to edit, or null to add one */
    public VenueDialog(UiContext ui, Venue old) {
        super(ui);
        this.old = old;
    }

    @Override protected String title() { return old == null ? "Add venue" : "Edit venue"; }

    @Override protected String action() { return "Save venue"; }

    @Override protected List<Node> fields() {
        name.setText(old == null ? "" : old.name());
        seats.setText(old == null ? "50" : String.valueOf(old.seats()));
        return List.of(caption("Venue name"), name, caption("Seats (1–" + Venue.MAX_SEATS + ")"), seats);
    }

    @Override protected Callable<Void> prepare() {
        var venue = new Venue(old == null ? 0 : old.id(), name.getText(), Inputs.whole("Seats", seats));
        return () -> {
            ui.services().venues.save(venue);
            return null;
        };
    }
}
