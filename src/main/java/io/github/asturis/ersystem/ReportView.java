package io.github.asturis.ersystem;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;
import java.util.logging.Level;
import static io.github.asturis.ersystem.TableViews.*;

/** Renders the attendance report: summary metrics, one row per event and a CSV export. */
final class ReportView {
    private ReportView() {}

    static void render(Stage stage, VBox body, AttendanceReport report) {
        var events = report.events();
        var t = TableViews.<Event>table();
        column(t, "Event", 200, e -> e.data().title());
        column(t, "Starts", 165, e -> TableViews.DATE.format(e.data().start()));
        column(t, "Booked", 90, e -> String.valueOf(e.data().booked()));
        column(t, "Capacity", 100, e -> String.valueOf(e.data().capacity()));
        column(t, "Occupancy", 115, e -> e.occupancyPercent() + "%");
        column(t, "Ticket value", 130, e -> Event.money(e.data().revenue()));
        t.getItems().setAll(events);
        var metrics = new HBox(14);
        for (var pair : List.of(List.of("Events", String.valueOf(events.size())),
                List.of("Confirmed seats", String.valueOf(report.seats())),
                List.of("Ticket value", Event.money(report.cents())))) {
            var metric = new VBox(4, label(pair.getFirst(), "muted"), label(pair.getLast(), "metric-value"));
            metric.getStyleClass().add("metric");
            metric.setMaxWidth(Double.MAX_VALUE);
            metric.setPrefWidth(1);
            HBox.setHgrow(metric, Priority.ALWAYS);
            metrics.getChildren().add(metric);
        }
        var export = new Button("Export CSV");
        export.getStyleClass().add("secondary");
        export.setOnAction(e -> export(stage, report));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bottom = new HBox(10, label(events.size() + " events", "muted"), spacer, export);
        bottom.setAlignment(Pos.CENTER_LEFT);
        body.getChildren().addAll(metrics, t, bottom);
    }

    private static void export(Stage stage, AttendanceReport report) {
        var chooser = new FileChooser();
        chooser.setTitle("Export attendance report");
        chooser.setInitialFileName("attendance-" + LocalDate.now() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV file", "*.csv"));
        var file = chooser.showSaveDialog(stage);
        if (file == null) return;
        try {
            // A byte order mark lets Excel detect UTF-8 for the euro sign and names with diacritics.
            Files.writeString(file.toPath(), "﻿" + report.toCsv(), StandardCharsets.UTF_8);
            Dialogs.message(stage, "Report exported", "Saved " + file.getName() + ".", false);
        } catch (IOException ex) {
            AppLog.LOG.log(Level.WARNING, "CSV export failed", ex);
            Dialogs.message(stage, "Couldn’t export report", "Check that the folder is writable and the file is not open.", false);
        }
    }
}
