package io.github.asturis.ersystem;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.function.*;
import java.util.concurrent.Callable;

final class Forms {
    private final Stage stage;
    private final ReservationService service;
    private final Runnable refresh;

    private final FxJobs jobs;

    Forms(Stage stage, ReservationService service, FxJobs jobs, Runnable refresh) {
        this.jobs = jobs;
        this.stage = stage;
        this.service = service;
        this.refresh = refresh;
    }

    private <T> void form(String title, String action, Supplier<Callable<T>> prepare, Consumer<T> success, Node... fields) {
        Dialog<ButtonType> dialog = Dialogs.create(stage, title);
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
        Consumer<String> fail = message -> {
            error.setText(message);
            pane.getScene().getWindow().sizeToScene();
        };
        dialog.setOnCloseRequest(e -> { if (jobs.busy()) e.consume(); });
        button.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            e.consume();
            try {
                // Capture all control values before handing work to the storage thread.
                jobs.submit(pane, prepare.get(), result -> {
                    dialog.setResult(submit);
                    success.accept(result);
                    refresh.run();
                }, fail);
            } catch (RuntimeException ex) {
                fail.accept(Dialogs.explain(ex));
            }
        });
        dialog.show();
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
        var hint = new Label("Login uses the first name, then a number if needed.");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.getStyleClass().add("muted");
        this.<String>form(publicForm ? "Participant account" : old == null ? "Add account" : "Edit account",
                old == null ? "Create account" : "Save account", () -> {
            if (!password.getText().equals(confirmation.getText()))
                throw new ValidationException("The passwords don’t match. Please try again.");
            String given = first.getText(), family = last.getText(), address = email.getText(), secret = password.getText();
            int index = access.getSelectionModel().getSelectedIndex();
            var scope = index == 0 ? null : Event.Kind.values()[index - 1];
            return () -> publicForm ? service.accounts.register(given, family, address, secret)
                    : service.accounts.manageAccount(old == null ? 0 : old.id(), given, family, address, scope, secret);
        }, publicForm ? registered : ignored -> {}, new Label("First name"), first, new Label("Last name"), last, new Label("Email"), email, permissions,
                new Label(old == null ? "Password" : "New password (optional)"), password,
                new Label("Confirm password"), confirmation, hint);
    }

    void changePassword() {
        var previous = new PasswordField();
        var replacement = new PasswordField();
        var confirm = new PasswordField();
        form("Change password", "Save password", () -> {
            String old = previous.getText(), next = replacement.getText();
            if (!next.equals(confirm.getText()))
                throw new ValidationException("The new passwords don’t match.");
            return () -> { service.accounts.changePassword(old, next); return null; };
        }, ignored -> Dialogs.message(stage, "Password updated", "Use your new password at the next sign-in.", false),
                new Label("Current password"), previous, new Label("New password · at least 8 characters"), replacement,
                new Label("Repeat new password"), confirm);
    }

    void speaker(Speaker old) {
        var name = new TextField(old == null ? "" : old.name());
        form(old == null ? "Add speaker" : "Edit speaker", "Save speaker",
                ()-> {
                    var speaker = new Speaker(old == null ? 0 : old.id(), name.getText());
                    return () -> { service.schedule.save(speaker); return null; };
                }, ignored -> {},
                new Label("Speaker or performer"), name);
    }

    void event(Event old) {
        jobs.run(service.schedule::speakers, people -> eventEditor(old, people));
    }

    private int whole(String field, TextField input) {
        try {
            return Integer.parseInt(input.getText().strip());
        } catch (NumberFormatException ex) {
            throw new ValidationException(field + " must be a whole number.");
        }
    }

    private void eventEditor(Event old, java.util.List<Speaker> people) {
        Event.Details d = old == null ? null : old.data();
        var title = new TextField(d == null ? "" : d.title());
        var venue = new TextField(d == null ? "" : d.venue());
        var day = new DatePicker(d == null ? LocalDate.now().plusDays(1) : d.start().toLocalDate());
        day.setEditable(false);
        day.setPrefWidth(218);
        var time = new TextField(d == null ? "18:00" : d.start().toLocalTime().toString());
        time.setPrefColumnCount(6);
        var kind = new ComboBox<Event.Kind>();
        if (service.accounts.current().administrator()) kind.getItems().addAll(Event.Kind.values());
        else kind.getItems().add(service.accounts.current().scope());
        kind.setValue(old == null ? kind.getItems().getFirst() : old.kind());
        var speaker = new ComboBox<Speaker>();
        speaker.getItems().setAll(people);
        speaker.setPromptText("Select speaker");
        if (d != null) speaker.setValue(d.speaker());
        var seats = new TextField(d == null ? "20" : String.valueOf(d.capacity()));
        var price = new TextField(d == null ? "0.00" : BigDecimal.valueOf(d.cents(), 2).toPlainString());
        var duration = new TextField(d == null ? "60" : String.valueOf(d.minutes()));
        var capacity = new Label();
        capacity.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> "Capacity (max " + kind.getValue().limit + ")", kind.valueProperty()));
        form(d == null ? "Add event" : "Edit event", "Save event", () -> {
            if (day.getValue() == null) throw new ValidationException("Select the event date.");
            LocalTime clock;
            try {
                clock = LocalTime.parse(time.getText().strip(), java.time.format.DateTimeFormatter
                        .ofPattern("HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT));
            } catch (DateTimeParseException ex) {
                throw new ValidationException("Enter a time from 00:00 to 23:59.");
            }
            String amount = price.getText().strip().replace(',', '.');
            if (!amount.matches("[0-9]{1,5}([.][0-9]{1,2})?"))
                throw new ValidationException("Enter a price in euros with up to two decimals.");
            int cents = new BigDecimal(amount).movePointRight(2).intValueExact();
            var event = kind.getValue().create(new Event.Details(d == null ? 0 : d.id(),
                    title.getText(), venue.getText(), day.getValue().atTime(clock), speaker.getValue(),
                    whole("Capacity", seats), cents, d == null ? 0 : d.booked(), d == null ? 0 : d.revenue(),
                    whole("Duration", duration)));
            return () -> { service.schedule.save(event); return null; };
        }, ignored -> {}, new Label("Event title"), title, new Label("Type and speaker"), new HBox(10, kind, speaker),
                new Label("Venue"), venue, new Label("Local date and time (HH:mm)"), new HBox(10, day, time),
                new Label("Duration in minutes"), duration,
                new HBox(10, new VBox(6, capacity, seats), new VBox(6, new Label("Price in euros"), price)));
    }

    void reserve(Event event) {
        var ticket = new ComboBox<Event.Ticket>();
        ticket.getItems().addAll(Event.Ticket.values());
        ticket.setValue(Event.Ticket.Standard);
        var total = new Label(Event.money(event.price(ticket.getValue())));
        total.getStyleClass().add("heading");
        ticket.valueProperty().addListener((o, previous, selected) -> total.setText(Event.money(event.price(selected))));
        var d = event.data();
        this.<BookingConfirmed>form("Reserve a seat", "Confirm reservation", () -> {
            var selected = ticket.getValue();
            return () -> service.bookings.reserve(event, selected);
        }, this::showConfirmation, new Label(d.title() + "   /   " + d.speaker()), new Label(d.venue() + "  ·  " + TableViews.when(event)),
                new Label("Ticket type"), ticket, total);
    }

    private void showConfirmation(BookingConfirmed confirmation) {
        Dialogs.message(stage, "Reservation confirmed  ·  " + confirmation.reference(),
                confirmation.title() + "  ·  " + Event.money(confirmation.cents())
                + "\nSuggested arrival  ·  " + TableViews.DATE.format(confirmation.arrival())
                + "\nFind your ticket in My bookings.", false);
    }
}
