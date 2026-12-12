package io.github.asturis.ersystem;

import javafx.scene.layout.*;
import java.util.List;
import static io.github.asturis.ersystem.TableViews.*;

final class ReportView {
    static void render(VBox body, List<Event> events) {
        long total = events.stream().mapToLong(e -> e.data().revenue()).sum();
        long seats = events.stream().mapToLong(e -> e.data().booked()).sum();
        var t = TableViews.<Event>table();
        column(t, "Event", 200, e -> e.data().title());
        column(t, "Starts", 165, e -> TableViews.DATE.format(e.data().start()));
        column(t, "Booked", 90, e -> String.valueOf(e.data().booked()));
        column(t, "Capacity", 100, e -> String.valueOf(e.data().capacity()));
        column(t, "Occupancy", 115, e -> (100L * e.data().booked() + e.data().capacity() / 2) / e.data().capacity() + "%");
        column(t, "Ticket value", 130, e -> Event.money(e.data().revenue()));
        t.getItems().setAll(events);
        var metrics = new HBox(14);
        for (var pair : List.of(List.of("Events", String.valueOf(events.size())),
                List.of("Confirmed seats", String.valueOf(seats)), List.of("Ticket value", Event.money(total)))) {
            var metric = new VBox(4, label(pair.getFirst(), "muted"), label(pair.getLast(), "metric-value"));
            metric.getStyleClass().add("metric");
            metric.setMaxWidth(Double.MAX_VALUE);
            metric.setPrefWidth(1);
            HBox.setHgrow(metric, Priority.ALWAYS);
            metrics.getChildren().add(metric);
        }
        body.getChildren().addAll(metrics, t);
    }
}
