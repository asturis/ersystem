package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.exception.ValidationException;
import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.UiContext;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Adds or edits an event. Managers can choose only their own event type. */
public final class EventDialog extends FormDialog<Void> {
    private final Event old;
    private final List<Speaker> speakerChoices;
    private final List<Venue> venueChoices;
    private final TextField title = new TextField();
    private final ComboBox<Event.Kind> kind = new ComboBox<>();
    private final ComboBox<Speaker> speaker = new ComboBox<>();
    private final ComboBox<Venue> venue = new ComboBox<>();
    private final DatePicker day = new DatePicker();
    private final TextField time = new TextField();
    private final TextField duration = new TextField();
    private final TextField seats = new TextField();
    private final TextField price = new TextField();

    private EventDialog(UiContext ui, Event old, List<Speaker> speakers, List<Venue> venues) {
        super(ui);
        this.old = old;
        this.speakerChoices = speakers;
        this.venueChoices = venues;
    }

    private record Choices(List<Speaker> speakers, List<Venue> venues) {}

    /** Loads the speaker and venue lists first, then opens the editor. @param old null to add an event */
    public static void open(UiContext ui, Event old, Runnable afterSave) {
        var services = ui.services();
        ui.jobs().run(() -> new Choices(services.speakers.find(""), services.venues.find("")), choices -> {
            if (choices.speakers().isEmpty() || choices.venues().isEmpty())
                Dialogs.message(ui.stage(), "Add a speaker and a venue first",
                        "An event needs a speaker and a venue. The administrator adds them under Speakers and Venues.");
            else new EventDialog(ui, old, choices.speakers(), choices.venues()).open(afterSave);
        });
    }

    @Override protected String title() { return old == null ? "Add event" : "Edit event"; }

    @Override protected String action() { return "Save event"; }

    @Override protected List<Node> fields() {
        var d = old == null ? null : old.details();
        var user = ui.services().accounts.current();
        for (var type : Event.Kind.values()) if (user.manages(type)) kind.getItems().add(type);
        kind.setValue(old == null ? kind.getItems().getFirst() : old.kind());
        speaker.getItems().setAll(speakerChoices);
        speaker.setPromptText("Select speaker");
        venue.getItems().setAll(venueChoices);
        venue.setPromptText("Select venue");
        venue.setMaxWidth(Double.MAX_VALUE);
        title.setText(d == null ? "" : d.title());
        day.setValue(d == null ? LocalDate.now().plusDays(1) : d.start().toLocalDate());
        day.setEditable(false);
        day.setPrefWidth(218);
        time.setText(d == null ? "18:00" : d.start().toLocalTime().toString());
        time.setPrefColumnCount(6);
        duration.setText(d == null ? "60" : String.valueOf(d.minutes()));
        seats.setText(d == null ? "20" : String.valueOf(d.capacity()));
        price.setText(d == null ? "0.00" : Money.plain(d.cents()));
        if (d != null) {
            speaker.setValue(choice(speakerChoices, d.speaker().id(), Speaker::id));
            venue.setValue(choice(venueChoices, d.venue().id(), Venue::id));
        }
        var capacity = new Label();
        capacity.textProperty().bind(Bindings.createStringBinding(() -> {
            int limit = kind.getValue().maxCapacity();
            if (venue.getValue() != null) limit = Math.min(limit, venue.getValue().seats());
            return "Capacity (max " + limit + ")";
        }, kind.valueProperty(), venue.valueProperty()));
        return List.of(caption("Event title"), title, caption("Type and speaker"), new HBox(10, kind, speaker),
                caption("Venue"), venue, caption("Local date and time (HH:mm)"), new HBox(10, day, time),
                caption("Duration in minutes"), duration,
                new HBox(10, new VBox(6, capacity, seats), new VBox(6, caption("Price in euros"), price)));
    }

    private static <T> T choice(List<T> items, int id, java.util.function.ToIntFunction<T> key) {
        return items.stream().filter(item -> key.applyAsInt(item) == id).findFirst().orElse(null);
    }

    @Override protected Callable<Void> prepare() {
        if (day.getValue() == null) throw new ValidationException("Select the event date.");
        var start = day.getValue().atTime(Inputs.time(time));
        var details = new Event.Details(old == null ? 0 : old.id(), title.getText(), venue.getValue(), start,
                Inputs.whole("Duration", duration), speaker.getValue(), Inputs.whole("Capacity", seats), Inputs.cents(price));
        var sales = old == null ? Event.Sales.NONE : old.sales();
        var event = kind.getValue().create(details, sales);
        return () -> {
            ui.services().events.save(event);
            return null;
        };
    }
}
