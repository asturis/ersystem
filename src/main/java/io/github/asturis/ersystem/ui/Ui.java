package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.model.Event;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/** Small factory methods and formats shared by the screens. */
public final class Ui {
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private Ui() {}

    public static Label label(String text, String styleClass) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    /** @return an empty region that takes the free width of an HBox. */
    public static Region spacer() {
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    public static String date(LocalDateTime time) { return DATE.format(time); }

    /** @return start and duration, for example {@code 05 Mar 2027, 18:30 · 60 min}. */
    public static String when(Event event) {
        return date(event.details().start()) + " · " + event.details().minutes() + " min";
    }
}
