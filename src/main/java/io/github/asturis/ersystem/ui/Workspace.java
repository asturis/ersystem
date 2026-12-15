package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.model.Area;
import io.github.asturis.ersystem.ui.dialog.PasswordDialog;
import io.github.asturis.ersystem.ui.page.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;

/** The signed-in window: role-specific menu, page heading and a banner for booking notices. */
public final class Workspace {
    private final UiContext ui;
    private final Runnable signOut;
    private final boolean demo;
    private final Label notice = Ui.label("", "notice");
    private final Runnable unsubscribe;

    public Workspace(UiContext ui, Runnable signOut, boolean demo) {
        this.ui = ui;
        this.signOut = signOut;
        this.demo = demo;
        notice.setWrapText(true);
        notice.managedProperty().bind(notice.textProperty().isNotEmpty());
        notice.visibleProperty().bind(notice.managedProperty());
        // Notices arrive on the storage thread; the label is updated on the JavaFX thread.
        unsubscribe = ui.services().bookings.subscribe(event -> Platform.runLater(() -> notice.setText(event.describe())));
    }

    /** Factory method: one page object per area. */
    private Page page(Area area) {
        return switch (area) {
            case EVENTS -> new EventsPage(ui);
            case BOOKINGS, MY_BOOKINGS -> new BookingsPage(ui);
            case SPEAKERS -> new SpeakersPage(ui);
            case VENUES -> new VenuesPage(ui);
            case ACCOUNTS -> new AccountsPage(ui);
            case REPORT -> new ReportPage(ui);
        };
    }

    public void navigate(Area area) {
        var user = ui.services().accounts.current();
        var identity = new HBox(10, Ui.label("ER", "mark"), Ui.label("ERSystem", "logo"));
        identity.setAlignment(Pos.CENTER_LEFT);
        var menu = new VBox(4, identity, Ui.label(demo ? "Demo · resets on exit" : "Local workspace", "role"));
        menu.getStyleClass().add("menu");
        menu.setPrefWidth(210);
        for (Area item : user.areas()) {
            var button = menuButton(item.toString(), item == area ? "active" : "nav", () -> navigate(item));
            button.setGraphic(icon(item));
            menu.getChildren().add(button);
        }
        var spring = new Region();
        VBox.setVgrow(spring, Priority.ALWAYS);
        menu.getChildren().addAll(spring, notice, new Separator(), Ui.label(user.name(), "account"),
                Ui.label(user.label(), "subtitle"));
        if (!demo) menu.getChildren().add(menuButton("Change password", "nav", () -> new PasswordDialog(ui).open(() -> {})));
        menu.getChildren().add(menuButton("Sign out", "nav", () -> {
            unsubscribe.run();
            ui.services().accounts.logout();
            signOut.run();
        }));
        var page = page(area);
        var intro = new VBox(5, Ui.label(area.toString(), "heading"), Ui.label(page.description(), "muted"));
        var body = new VBox(20, Ui.label("Workspace     /     " + area, "crumb"), intro);
        body.setPadding(new Insets(20, 36, 26, 36));
        var root = new BorderPane(body);
        root.setLeft(menu);
        ui.stage().getScene().setRoot(root);
        page.render(body);
    }

    private static Button menuButton(String text, String style, Runnable action) {
        var button = new Button(text);
        button.getStyleClass().add(style);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static SVGPath icon(Area area) {
        var path = new SVGPath();
        path.setContent(switch (area) {
            case EVENTS -> "M1 3 H15 V15 H1 Z M1 7 H15 M5 1 V5 M11 1 V5";
            case ACCOUNTS -> "M1 2 H15 V14 H1 Z M4 6 H8 M4 10 H12";
            case SPEAKERS -> "M5 5 A3 3 0 1 0 11 5 A3 3 0 1 0 5 5 M1 15 Q2 6 15 13 L15 15";
            case VENUES -> "M1 15 V6 L8 1 L15 6 V15 Z M6 15 V10 H10 V15";
            case REPORT -> "M1 1 V15 H16 M5 12 V8 M9 12 V3 M13 12 V6";
            case BOOKINGS, MY_BOOKINGS -> "M1 3 H15 V7 Q11 9 15 11 V14 H1 V11 Q5 9 1 7 Z M10 5 V7 M10 10 V12";
        });
        path.getStyleClass().add("icon");
        return path;
    }
}
