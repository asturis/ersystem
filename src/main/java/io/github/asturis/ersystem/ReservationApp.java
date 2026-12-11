package io.github.asturis.ersystem;

import javafx.application.Application;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;

public final class ReservationApp extends Application {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    private SqliteRepository repository;
    private ReservationService service;
    private Forms forms;
    private Stage stage;
    private String page;
    private Runnable reload = () -> {};

    private Throwable startupFailure;

    // JavaFX calls init on its launcher thread. Only start and subsequent handlers touch controls.
    @Override public void init() {
        try {
            var directory = Path.of(System.getProperty("user.home"), ".ersystem");
            Files.createDirectories(directory);
            repository = new SqliteRepository("jdbc:sqlite:" + directory.resolve("events.db"));
        } catch (Exception | LinkageError error) {
            startupFailure = error;
        }
    }

    @Override public void start(Stage window) {
        stage = window;
        Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            if (stage.isShowing()) {
                new Alert(Alert.AlertType.ERROR, "Unexpected error. Please reopen this view.").showAndWait();
            } else javafx.application.Platform.exit();
        });
        try {
            stage.setTitle("ERSystem  •  Event Reservation System");
            if (startupFailure != null)
                throw new IllegalStateException("Could not open the database. " + startupFailure.getMessage(), startupFailure);
            show(window, new ReservationService(repository, repository, repository));
        } catch (Exception | LinkageError ex) {
            ex.printStackTrace();
            try {
                new Alert(Alert.AlertType.ERROR, "Startup failed. " + ex.getMessage()).showAndWait();
            } finally {
                javafx.application.Platform.exit();
            }
        }
    }

    void show(Stage window, ReservationService session) {
        stage = window;
        service = session;
        forms = new Forms(stage, service, () -> reload.run());
        var scene = new Scene(new StackPane(), 1210, 760);
        Dialogs.style(scene.getStylesheets());
        stage.setScene(scene);
        stage.setMinWidth(1040);
        stage.setMinHeight(590);
        login();
        stage.show();
    }

    @Override public void stop() throws Exception {
        if (repository != null) repository.close();
    }

    private Label label(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private Button button(String text, String style, Runnable action) {
        var b = new Button(text);
        b.getStyleClass().add(style);
        b.setOnAction(e -> attempt(action));
        return b;
    }

    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            if (ex.getCause() != null) ex.printStackTrace();
            Dialogs.message(stage, "Couldn’t complete action", ex.getMessage(), false);
        }
    }

    private void login() {
        reload = () -> {};
        var email = new TextField();
        email.setPromptText("First name or legacy email");
        var password = new PasswordField();
        password.setPromptText("Password");
        var submit = button("Sign in", "primary", () -> {
            service.login(email.getText(), password.getText());
            password.clear();
            navigate("Events");
        });
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);
        var create = button("Create participant account", "link", () -> forms.account(null, address -> {
            email.setText(address);
            password.clear();
            password.requestFocus();
        }));
        var card = new VBox(14, label("ER   /   Event reservations", "brand"), label("Sign in", "heading"),
                email, password, submit, create);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMaxSize(446, Region.USE_PREF_SIZE);
        card.getStyleClass().add("card");
        var demos = new HBox(8);
        for (var role : User.Role.values()) {
            demos.getChildren().add(button(role.name(), "secondary", () -> {
                switch (role) {
                    case Administrator -> { email.setText("admin@example.com"); password.setText("Organize21!"); }
                    case Manager -> { email.setText("Morgan"); password.setText("Vale"); }
                    case Participant -> { email.setText("Sam"); password.setText("Lee"); }
                }
                submit.requestFocus();
            }));
        }
        card.getChildren().addAll(new Separator(), label("Fill in a demo account", "muted"), demos);
        var root = new StackPane(card);
        root.getStyleClass().add("login");
        stage.getScene().setRoot(root);
    }

    private void navigate(String destination) {
        reload = () -> {};
        page = destination;
        var user = service.current();
        var monogram = label("ER", "mark");
        var identity = new HBox(10, monogram, label("ERSystem", "logo"));
        identity.setAlignment(Pos.CENTER_LEFT);
        var menu = new VBox(4, identity, label("Workspace", "role"));
        menu.getStyleClass().add("menu");
        menu.setPrefWidth(210);
        var pages = switch (user.role()) {
            case Administrator -> List.of("Events", "Bookings", "Speakers", "Accounts", "Report");
            case Manager -> List.of("Events", "Bookings", "Report");
            case Participant -> List.of("Events", "My bookings");
        };
        for (String name : pages) {
            var item = button(name, page.equals(name) ? "active" : "nav", () -> navigate(name));
            item.setGraphic(icon(name));
            item.setMaxWidth(Double.MAX_VALUE);
            menu.getChildren().add(item);
        }
        var spring = new Region();
        VBox.setVgrow(spring, Priority.ALWAYS);
        menu.getChildren().addAll(spring, new Separator(), label(user.name(), "account"), label(user.scope() == null ? user.role().name() : "Manager · " + user.scope(), "subtitle"), button("Sign out", "nav", () -> {
            service.logout();
            login();
        }));
        String description = switch (page) {
            case "Events" -> user.staff() ? "Schedule events and manage seat limits." : "Choose an upcoming event to reserve a seat.";
            case "Accounts" -> "Manage participants and assign managers to an event type.";
            case "Speakers" -> "Manage speakers and performers for your events.";
            case "Report" -> "Occupancy and ticket value for the events you manage.";
            case "Bookings" -> "Look up a participant or check a ticket reference.";
            default -> "Your confirmed tickets and reservation details.";
        };
        var intro = new VBox(5, label(page, "heading"), label(description, "muted"));
        var body = new VBox(20, label("Workspace     /     " + page, "crumb"), intro);
        body.setPadding(new Insets(20, 36, 26, 36));
        switch (page) {
            case "Events" -> events(body, user.staff());
            case "Accounts" -> accounts(body);
            case "Speakers" -> speakers(body);
            case "Report" -> report(body);
            default -> bookings(body, user.staff());
        }
        var root = new BorderPane(body);
        root.setLeft(menu);
        stage.getScene().setRoot(root);
    }

    private javafx.scene.shape.SVGPath icon(String name) {
        var path = new javafx.scene.shape.SVGPath();
        path.setContent(switch (name) {
            case "Events" -> "M1 3 H15 V15 H1 Z M1 7 H15 M5 1 V5 M11 1 V5";
            case "Accounts" -> "M1 2 H15 V14 H1 Z M4 6 H8 M4 10 H12";
            case "Speakers" -> "M5 5 A3 3 0 1 0 11 5 A3 3 0 1 0 5 5 M1 15 Q2 6 15 13 L15 15";
            case "Report" -> "M1 1 V15 H16 M5 12 V8 M9 12 V3 M13 12 V6";
            default -> "M1 3 H15 V7 Q11 9 15 11 V14 H1 V11 Q5 9 1 7 Z M10 5 V7 M10 10 V12";
        });
        path.getStyleClass().add("icon");
        return path;
    }

    private <T> TableView<T> table() {
        var table = new TableView<T>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No matching records"));
        table.setFixedCellSize(46);
        VBox.setVgrow(table, Priority.ALWAYS);
        return table;
    }

    private <T> void column(TableView<T> table, String title, int width, Function<T,String> value) {
        var column = new TableColumn<T,String>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTooltip(empty || item == null || item.isBlank() ? null : new Tooltip(item));
            }
        });
        if (title.equals("Type") || title.equals("Ticket")) {
            column.setCellFactory(c -> new TableCell<>() {
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty || item == null ? null : label(item, "tag-" + item));
                }
            });
        }
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(value.apply(row.getValue())));
        table.getColumns().add(column);
    }

    private <T> Button selected(TableView<T> table, String text, String style, Consumer<T> action) {
        var b = button(text, style, () -> action.accept(table.getSelectionModel().getSelectedItem()));
        b.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        return b;
    }

    private void confirm(String question, Runnable action) {
        if (Dialogs.message(stage, question, "This action cannot be undone.", true)) {
            action.run();
            reload.run();
        }
    }

    private <T> void list(VBox body, TableView<T> table, Supplier<List<T>> source, String prompt,
                          Function<T,String> keywords, List<String> options, BiPredicate<T,String> filter, Button... actions) {
        var search = new TextField();
        search.setPromptText(prompt);
        HBox.setHgrow(search, Priority.ALWAYS);
        var choice = new ComboBox<String>();
        choice.getItems().addAll(options);
        choice.getSelectionModel().selectFirst();
        var toolbar = new HBox(10, search);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        if (options.size() > 1) toolbar.getChildren().add(choice);
        var count = label("", "muted");
        List<T> rows = new ArrayList<>();
        Runnable apply = () -> {
            String term = search.getText().strip().toLowerCase(Locale.ROOT);
            table.getItems().setAll(rows.stream().filter(row -> keywords.apply(row).toLowerCase(Locale.ROOT).contains(term)
                    && filter.test(row, choice.getValue())).toList());
            count.setText(table.getItems().size() + " results");
        };
        reload = () -> {
            rows.clear();
            rows.addAll(source.get());
            apply.run();
        };
        search.textProperty().addListener((o, a, b) -> apply.run());
        choice.valueProperty().addListener((o, previous, selected) -> apply.run());
        reload.run();
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bottom = new HBox(10, count, spacer);
        bottom.setAlignment(Pos.CENTER_LEFT);
        for (Button action : actions) {
            if (action.getText().startsWith("+")) toolbar.getChildren().add(action);
            else bottom.getChildren().add(action);
        }
        body.getChildren().addAll(toolbar, table, bottom);
    }

    private void events(VBox body, boolean admin) {
        var t = this.<Event>table();
        column(t, "Event", 170, e -> e.data().title());
        column(t, "Type", 93, e -> e.kind().name());
        column(t, "Starts", 155, e -> DATE.format(e.data().start()));
        column(t, "Venue", 104, e -> e.data().venue());
        column(t, "Speaker", 137, e -> e.data().speaker().name());
        column(t, "Seats left", 85, e -> e.available() == 0 ? "Full" : e.available() + " / " + e.data().capacity());
        column(t, "Standard", 85, e -> Event.money(e.data().cents()));
        List<Button> actions = admin ? List.of(
                selected(t, "Delete", "danger", e -> confirm("Delete " + e.data().title() + "?", () -> service.delete(e))),
                selected(t, "Edit event", "secondary", forms::event),
                button("+ Add event", "primary", () -> forms.event(null)))
                : List.of(selected(t, "Reserve a seat", "primary", forms::reserve));
        list(body, t, service::events, "Search events, venues or speakers",
                e -> e.data().title() + " " + e.data().venue() + " " + e.data().speaker(),
                service.current().scope() == null ? List.of("All types", "Workshop", "Lecture", "Concert", "Seats available")
                        : List.of(service.current().scope().name(), "Seats available"),
                (e, f) -> (admin || e.data().start().isAfter(LocalDateTime.now())) &&
                        (f.equals("All types") || f.equals(e.kind().name()) ||
                                f.equals("Seats available") && e.available() > 0 && e.data().start().isAfter(LocalDateTime.now())),
                actions.toArray(Button[]::new));
    }

    private void accounts(VBox body) {
        var t = this.<User>table();
        column(t, "Name", 170, User::name);
        column(t, "Email", 230, User::email);
        column(t, "Login", 160, u -> u.login() == null ? u.email() : u.login());
        column(t, "Role", 135, u -> u.role().name());
        column(t, "Assignment", 130, u -> u.scope() == null ? "—" : u.scope().name());
        list(body, t, service::accounts, "Search by name or email", u -> u.name() + " " + u.email(),
                List.of("All roles", "Participant", "Manager", "Administrator"),
                (u, f) -> f.equals("All roles") || u.role().name().equals(f),
                selected(t, "Delete", "danger", u -> confirm("Delete " + u.name() + "?", () -> service.delete(u))),
                selected(t, "Edit account", "secondary", u -> {
                    if (u.administrator()) throw new IllegalStateException("The administrator account is protected.");
                    forms.account(u, null);
                }), button("+ Add account", "primary", () -> forms.account(null, null)));
    }

    private void speakers(VBox body) {
        var t = this.<Speaker>table();
        column(t, "Speaker or performer", 400, Speaker::name);
        var program = service.events();
        column(t, "Scheduled events", 400, s -> program.stream().filter(e -> e.data().speaker().id() == s.id())
                .map(e -> e.data().title()).collect(java.util.stream.Collectors.joining(", ")));
        list(body, t, service::speakers, "Search by name", Speaker::name, List.of("All"), (s, f) -> true,
                selected(t, "Delete", "danger", s -> confirm("Delete " + s + "?", () -> service.delete(s))),
                selected(t, "Edit speaker", "secondary", forms::speaker),
                button("+ Add speaker", "primary", () -> forms.speaker(null)));
    }

    private void bookings(VBox body, boolean admin) {
        var t = this.<Booking>table();
        column(t, "Reference", 100, Booking::reference);
        column(t, "Event", 155, b -> b.event().data().title());
        column(t, "Starts", 154, b -> DATE.format(b.event().data().start()));
        if (admin) {
            column(t, "Participant", 117, b -> b.participant().name());
            column(t, "Email", 170, b -> b.participant().email());
        } else column(t, "Venue", 140, b -> b.event().data().venue());
        column(t, "Ticket", 90, b -> b.ticket().name());
        column(t, "Price", 80, b -> Event.money(b.cents()));
        list(body, t, service::bookings, admin ? "Search by reference, event or participant" : "Search by reference or event",
                b -> b.reference() + " " + b.event().data().title() + " " + b.participant().name() + " " + b.participant().email(),
                List.of("All tickets", "Standard", "Student"), (b, f) -> f.equals("All tickets") || f.equals(b.ticket().name()),
                selected(t, "Cancel booking", "danger", b -> confirm("Cancel " + b.reference() + "?", () -> service.cancel(b))));
    }

    private void report(VBox body) {
        var events = service.events();
        long total = events.stream().mapToLong(e -> e.data().revenue()).sum();
        long seats = events.stream().mapToLong(e -> e.data().booked()).sum();
        var t = this.<Event>table();
        column(t, "Event", 200, e -> e.data().title());
        column(t, "Starts", 165, e -> DATE.format(e.data().start()));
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
