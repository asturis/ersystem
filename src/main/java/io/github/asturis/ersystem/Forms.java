package io.github.asturis.ersystem;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;

final class Forms {
    private final Stage stage;
    private final ReservationService service;
    private final Runnable refresh;

    Forms(Stage stage, ReservationService service, Runnable refresh) {
        this.stage = stage;
        this.service = service;
        this.refresh = refresh;
    }

    private void form(String title, String action, Runnable save, Node... fields) {
        Dialog<Void> dialog = Dialogs.create(stage, title);
        var pane = dialog.getDialogPane();
        var error = new Label();
        error.getStyleClass().add("error");
        error.setWrapText(true);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        var content = new VBox(7, fields);
        content.setPrefWidth(390);
        content.setPadding(new Insets(10));
        content.getChildren().add(error);
        pane.setContent(content);
        var submit = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(ButtonType.CANCEL, submit);
        var button = (Button) pane.lookupButton(submit);
        button.getStyleClass().add("primary");
        button.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try {
                save.run();
            } catch (NumberFormatException | ArithmeticException | DateTimeParseException ex) {
                error.setText("Check the date, HH:mm time, whole seats and price (e.g. 12.50).");
                e.consume();
            } catch (RuntimeException ex) {
                error.setText(ex.getMessage());
                e.consume();
            }
            if (e.isConsumed()) dialog.getDialogPane().getScene().getWindow().sizeToScene();
        });
        dialog.showAndWait();
        refresh.run();
    }

    void account(User old, Consumer<String> registered) {
        boolean publicForm = registered != null;
        String[] parts = old == null ? new String[]{"", ""} : old.name().split(" ", 2);
        var first = new TextField(parts[0]);
        var last = new TextField(parts.length == 2 ? parts[1] : "");
        var email = new TextField(old == null ? "" : old.email());
        var access = new ComboBox<String>();
        access.getItems().add("Participant");
        for (var kind : Event.Kind.values()) access.getItems().add("Manager · " + kind);
        access.getSelectionModel().select(old == null || old.scope() == null ? 0 : old.scope().ordinal() + 1);
        var permissions = new VBox(7, new Label("Role and assigned event type"), access);
        permissions.setVisible(!publicForm);
        permissions.setManaged(!publicForm);
        var password = new PasswordField();
        var confirmation = new PasswordField();
        password.setPromptText(old == null ? "At least 8 characters" : "Leave blank to keep current password");
        confirmation.setPromptText("Repeat password");
        var hint = new Label("Your login starts with your first name. A number is added if needed.");
        hint.setWrapText(true);
        hint.getStyleClass().add("muted");
        form(publicForm ? "Participant account" : old == null ? "Add account" : "Edit account",
                old == null ? "Create account" : "Save account", () -> {
            if (!password.getText().equals(confirmation.getText()))
                throw new IllegalArgumentException("The passwords don’t match. Please try again.");
            if (publicForm) {
                String assigned = service.register(first.getText(), last.getText(), email.getText(), password.getText());
                registered.accept(assigned);
            } else {
                int index = access.getSelectionModel().getSelectedIndex();
                service.manageAccount(old == null ? 0 : old.id(), first.getText(), last.getText(), email.getText(),
                        index == 0 ? null : Event.Kind.values()[index - 1], password.getText());
            }
        }, new Label("First name"), first, new Label("Last name"), last, new Label("Email"), email, permissions,
                new Label(old == null ? "Password" : "New password (optional)"), password,
                new Label("Confirm password"), confirmation, hint);
    }

    void speaker(Speaker old) {
        var name = new TextField(old == null ? "" : old.name());
        form(old == null ? "Add speaker" : "Edit speaker", "Save speaker",
                () -> service.save(new Speaker(old == null ? 0 : old.id(), name.getText())),
                new Label("Speaker or performer"), name);
    }

    void event(Event old) {
        Event.Details d = old == null ? null : old.data();
        var title = new TextField(d == null ? "" : d.title());
        var venue = new TextField(d == null ? "" : d.venue());
        var day = new DatePicker(d == null ? LocalDate.now().plusDays(1) : d.start().toLocalDate());
        day.setEditable(false);
        day.setPrefWidth(218);
        var time = new TextField(d == null ? "18:00" : d.start().toLocalTime().toString());
        time.setPrefColumnCount(6);
        var kind = new ComboBox<Event.Kind>();
        if (service.current().administrator()) kind.getItems().addAll(Event.Kind.values());
        else kind.getItems().add(service.current().scope());
        kind.setValue(old == null ? kind.getItems().getFirst() : old.kind());
        var speaker = new ComboBox<Speaker>();
        speaker.getItems().setAll(service.speakers());
        speaker.setPromptText("Select speaker");
        if (d != null) speaker.setValue(d.speaker());
        var seats = new TextField(d == null ? "20" : String.valueOf(d.capacity()));
        var price = new TextField(d == null ? "0.00" : BigDecimal.valueOf(d.cents(), 2).toPlainString());
        form(d == null ? "Add event" : "Edit event", "Save event", () -> {
            if (day.getValue() == null || !time.getText().matches("[0-9]{2}:[0-9]{2}"))
                throw new IllegalArgumentException("Select a date and enter time as HH:mm.");
            var start = day.getValue().atTime(LocalTime.parse(time.getText()));
            int cents = new BigDecimal(price.getText().strip().replace(',', '.')).movePointRight(2).intValueExact();
            service.save(kind.getValue().create(new Event.Details(d == null ? 0 : d.id(),
                    title.getText(), venue.getText(), start, speaker.getValue(), Integer.parseInt(seats.getText()),
                    cents, d == null ? 0 : d.booked(), d == null ? 0 : d.revenue())));
        }, new Label("Event title"), title, new Label("Type and speaker"), new HBox(10, kind, speaker),
                new Label("Venue"), venue, new Label("Local date and time (HH:mm)"), new HBox(10, day, time),
                new Label("Capacity  ·  Workshop 30, lecture 300, concert 2,000"), seats, new Label("Standard price in euros"), price);
    }

    void reserve(Event event) {
        var ticket = new ComboBox<Event.Ticket>();
        ticket.getItems().addAll(Event.Ticket.values());
        ticket.setValue(Event.Ticket.Standard);
        var total = new Label(Event.money(event.price(ticket.getValue())));
        total.getStyleClass().add("heading");
        ticket.valueProperty().addListener((o, previous, selected) -> total.setText(Event.money(event.price(selected))));
        var d = event.data();
        form("Reserve a seat", "Confirm reservation", () -> {
            String ref = service.reserve(event, ticket.getValue());
            Dialogs.message(stage, "Reservation confirmed  ·  " + ref,
                    d.title() + "  ·  " + total.getText() + "\nFind your ticket in My bookings.", false);
        }, new Label(d.title() + "   /   " + d.speaker()), new Label(d.venue() + "  ·  " + ReservationApp.DATE.format(d.start())),
                new Label("Ticket type"), ticket, total);
    }
}
