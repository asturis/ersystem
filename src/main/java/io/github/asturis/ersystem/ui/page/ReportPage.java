package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Money;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.service.AttendanceReport;
import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.Ui;
import io.github.asturis.ersystem.ui.UiContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Attendance report: summary figures, one row per event, a type filter and a CSV export. */
public final class ReportPage extends ListPage<Event> {
    private static final Logger LOG = Logger.getLogger(ReportPage.class.getName());
    private static final String ALL = "All types";
    private static final List<String> FIGURES = List.of("Events", "Confirmed seats", "Occupancy", "Ticket value");

    private final User user;
    private final List<Label> values = new ArrayList<>();
    private AttendanceReport report = new AttendanceReport(List.of());

    public ReportPage(UiContext ui) {
        super(ui);
        user = ui.services().accounts.current();
    }

    @Override public String description() { return "Occupancy and ticket value for the events you manage."; }

    @Override protected void defineColumns() {
        column("Event", 200, Event::title);
        tagColumn("Type", 93, e -> e.kind().toString());
        column("Starts", 165, e -> Ui.date(e.details().start()));
        column("Booked", 80, e -> String.valueOf(e.sales().booked()));
        column("Capacity", 90, e -> String.valueOf(e.details().capacity()));
        column("Occupancy", 100, e -> e.occupancyPercent() + "%");
        column("Ticket value", 120, e -> Money.format(e.sales().revenue()));
    }

    @Override protected String searchPrompt() { return "Search events, venues or speakers"; }

    @Override protected List<String> filterOptions() {
        var kinds = Arrays.stream(Event.Kind.values()).filter(user::manages).map(Event.Kind::toString).toList();
        if (kinds.size() == 1) return kinds;
        var options = new ArrayList<>(List.of(ALL));
        options.addAll(kinds);
        return options;
    }

    @Override protected List<Event> load(String text, String filter) {
        var kind = Arrays.stream(Event.Kind.values()).filter(k -> k.toString().equals(filter)).findFirst().orElse(null);
        return ui.services().reports.report(kind, text).events();
    }

    @Override protected Node header() {
        var row = new HBox(14);
        for (String name : FIGURES) {
            var value = Ui.label("", "metric-value");
            values.add(value);
            var metric = new VBox(4, Ui.label(name, "muted"), value);
            metric.getStyleClass().add("metric");
            metric.setMaxWidth(Double.MAX_VALUE);
            metric.setPrefWidth(1);
            HBox.setHgrow(metric, Priority.ALWAYS);
            row.getChildren().add(metric);
        }
        return row;
    }

    /** Totals are computed from exactly the rows on screen, so they always match the table. */
    @Override protected void shown(List<Event> rows) {
        report = new AttendanceReport(rows);
        values.get(0).setText(String.valueOf(rows.size()));
        values.get(1).setText(String.valueOf(report.seats()));
        values.get(2).setText(report.occupancyPercent() + "%");
        values.get(3).setText(Money.format(report.cents()));
    }

    @Override protected List<Button> rowActions() {
        return List.of(button("Export CSV", "secondary", this::export));
    }

    private void export() {
        var chooser = new FileChooser();
        chooser.setTitle("Export attendance report");
        chooser.setInitialFileName("attendance-" + LocalDate.now() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV file", "*.csv"));
        var file = chooser.showSaveDialog(ui.stage());
        if (file == null) return;
        try {
            // A byte order mark lets Excel detect UTF-8 for the euro sign and names with diacritics.
            Files.writeString(file.toPath(), "﻿" + report.toCsv(), StandardCharsets.UTF_8);
            Dialogs.message(ui.stage(), "Report exported", "Saved " + file.getName() + ".");
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "CSV export failed", ex);
            Dialogs.message(ui.stage(), "Couldn’t export report", "Check that the folder is writable and the file is not open.");
        }
    }
}
