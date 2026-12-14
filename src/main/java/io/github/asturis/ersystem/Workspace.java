package io.github.asturis.ersystem;

import javafx.application.Platform;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.util.*;
import static io.github.asturis.ersystem.TableViews.*;

/** The signed-in screen: role-specific navigation, page header and a banner for booking notices. */
final class Workspace {
    private final Stage stage;
    private final ReservationService service;
    private final FxJobs jobs;
    private final Runnable signOut;
    private final boolean demo;
    private final DirectoryViews pagesView;
    private final Label notice = label("", "notice");
    private final Runnable unsubscribe;

    Workspace(Stage stage, ReservationService service, FxJobs jobs, Runnable signOut, boolean demo) {
        this.stage = stage;
        this.service = service;
        this.jobs = jobs;
        this.signOut = signOut;
        this.demo = demo;
        this.pagesView = new DirectoryViews(stage, service, jobs);
        notice.setWrapText(true);
        notice.managedProperty().bind(notice.textProperty().isNotEmpty());
        notice.visibleProperty().bind(notice.managedProperty());
        // Notices arrive on the storage thread. Only the latest one is shown.
        unsubscribe = service.bookings.subscribe(event -> Platform.runLater(() -> notice.setText(event.describe())));
    }

    void navigate(String destination) {
        String page = destination;
        var user = service.accounts.current();
        var monogram = label("ER", "mark");
        var identity = new HBox(10, monogram, label("ERSystem", "logo"));
        identity.setAlignment(Pos.CENTER_LEFT);
        var menu = new VBox(4, identity, label(demo ? "Demo · resets on exit" : "Local workspace", "role"));
        menu.getStyleClass().add("menu");
        menu.setPrefWidth(210);
        var pages = switch (user.role()) {
            case Administrator -> List.of("Events", "Bookings", "Speakers", "Accounts", "Report");
            case Manager -> List.of("Events", "Bookings", "Report");
            case Participant -> List.of("Events", "My bookings");
        };
        for (String name : pages) {
            var item = pagesView.button(name, page.equals(name) ? "active" : "nav", () -> navigate(name));
            item.setGraphic(icon(name));
            item.setMaxWidth(Double.MAX_VALUE);
            menu.getChildren().add(item);
        }
        var spring = new Region();
        VBox.setVgrow(spring, Priority.ALWAYS);
        String roleName = user.scope() == null ? user.role().name() : "Manager · " + user.scope();
        menu.getChildren().addAll(spring, notice, new Separator(), label(user.name(), "account"), label(roleName, "subtitle"));
        if (!demo) menu.getChildren().add(pagesView.button("Change password", "nav",
                () -> new Forms(stage, service, jobs, () -> {}).changePassword()));
        menu.getChildren().add(pagesView.button("Sign out", "nav", () -> {
            unsubscribe.run();
            service.accounts.logout();
            signOut.run();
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
        var root = new BorderPane(body);
        root.setLeft(menu);
        stage.getScene().setRoot(root);
        switch (page) {
            case "Events" -> pagesView.events(body, user.staff());
            case "Accounts" -> pagesView.accounts(body);
            case "Speakers" -> jobs.run(service.schedule::events, events -> pagesView.speakers(body, events));
            case "Report" -> jobs.run(service.schedule::report, report -> ReportView.render(stage, body, report));
            default -> pagesView.bookings(body, user.staff());
        }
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

}
