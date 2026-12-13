package io.github.asturis.ersystem;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "screens", matches = "true")
class ScreenTest {
    private Stage stage;
    private final ReservationApp app = new ReservationApp();

    @Test void walkthrough() throws Exception {
        var task = new FutureTask<Void>(() -> {
            try {
                var db = new SqliteRepository("jdbc:sqlite::memory:");
                stage = new Stage();
                app.show(stage, db, true);
                snapshot("setup");
                ((TextField) stage.getScene().lookup(".text-field")).setText("owner@example.com");
                stage.getScene().getRoot().lookupAll(".password-field")
                        .forEach(n -> ((PasswordField) n).setText("OwnerPass!"));
                click("Create administrator");
                assertTrue(table().getItems().isEmpty());
                click("Sign out");
                snapshot("login");
                click("Create participant account");
                {
                    var pane = dialog();
                    modalSnapshot("registration", pane);
                    var fields = pane.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                            .map(TextField.class::cast).toList();
                    fields.get(0).setText("Jamie");
                    fields.get(1).setText("Rose");
                    fields.get(2).setText("jamie@example.com");
                    fields.get(3).setText("ChosenPass!");
                    var submit = (Button) pane.lookupButton(pane.getButtonTypes().getLast());
                    submit.fire();
                    if (((Label) pane.lookup(".error")).getText().contains("match")) {
                        fields.get(4).setText("ChosenPass!");
                        submit.fire();
                    } else {
                        ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
                    }
                }
                ready();
                assertEquals("jamie", ((TextField) stage.getScene().lookup(".text-field")).getText());
                login("jamie", "ChosenPass!");
                assertTrue(table().getItems().isEmpty());
                click("Sign out");
                click("Participant");
                assertTrue(stage.getScene().getRoot().lookupAll(".button").stream()
                        .noneMatch(node -> node instanceof Button b && b.getText().equals("Report")));
                var table = (TableView<?>) stage.getScene().lookup(".table-view");
                assertEquals(12, table.getItems().size());
                var search = (TextField) stage.getScene().lookup(".text-field");
                search.setText("Wheel throwing");
                assertEquals(1, table.getItems().size());
                search.clear();
                var filter = (ComboBox<?>) stage.getScene().lookup(".combo-box");
                filter.getSelectionModel().selectLast();
                assertEquals(11, table.getItems().size());
                filter.getSelectionModel().selectFirst();
                table.getSelectionModel().select(0);
                snapshot("events");
                click("Reserve a seat");
                {
                    var pane = dialog();
                    ((ComboBox<?>) pane.lookup(".combo-box")).getSelectionModel().select(1);
                    modalSnapshot("reserve", pane);

                    var confirm = pane.getButtonTypes().getLast();
                    ((Button) pane.lookupButton(confirm)).fire();
                }
                ready();
                var confirmation = dialog();
                assertTrue(confirmation.lookupAll(".label").stream()
                        .anyMatch(node -> ((Label) node).getText().contains("Suggested arrival")
                                && ((Label) node).getText().contains("15:50")));
                modalSnapshot("confirmed", confirmation);
                ((Button) confirmation.lookupButton(ButtonType.OK)).fire();
                ready();
                click("My bookings");
                var booked = (Booking) table().getItems().getFirst();
                assertEquals(Event.Ticket.Student, booked.ticket());
                assertEquals(2000, booked.cents());
                snapshot("ticket");
                click("Sign out");
                click("Manager");
                snapshot("manager");
                assertEquals(4, ((TableView<?>) stage.getScene().lookup(".table-view")).getItems().size());
                click("Sign out");
                click("Administrator");
                click("Accounts");
                snapshot("accounts");
                click("+ Add account");
                {
                    var pane = dialog();
                    ((ComboBox<?>) pane.lookup(".combo-box")).getSelectionModel().select(1);
                    modalSnapshot("account", pane);
                    ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
                }
                ready();
                click("Speakers");
                snapshot("speakers");
                click("+ Add speaker");
                {
                    var pane = dialog();
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                    modalSnapshot("validation", pane);
                    ((TextField) pane.lookup(".text-field")).setText("Test speaker");
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                }
                ready();
                assertEquals(12, table().getItems().size());
                click("Bookings");
                snapshot("bookings");
                click("Report");
                snapshot("report");
                assertReport(12, 79, "€1409.69");
                click("Events");
                click("+ Add event");
                {
                    var pane = dialog();
                    modalSnapshot("editor", pane);
                    var fields = pane.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                            .map(TextField.class::cast).filter(f -> f.getText().isEmpty()).toList();
                    fields.get(0).setText("New event");
                    fields.get(1).setText("New hall");
                    pane.lookupAll(".combo-box").stream().filter(ComboBox.class::isInstance)
                            .map(ComboBox.class::cast).forEach(box -> box.getSelectionModel().selectFirst());
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                }
                ready();
                assertEquals(13, table().getItems().size());
                click("Sign out");

                click("Manager");
                click("Bookings");
                ((TextField) stage.getScene().lookup(".text-field")).setText(booked.reference());
                var roster = (TableView<?>) stage.getScene().lookup(".table-view");
                assertEquals(1, roster.getItems().size());
                roster.getSelectionModel().selectFirst();
                Platform.runLater(() -> ((Button) dialog().lookupButton(ButtonType.OK)).fire());
                click("Cancel booking");
                assertTrue(roster.getItems().isEmpty());
                click("Report");
                assertReport(5, 26, "€606.09");

                click("Sign out");
                click("Administrator");
                click("Report");
                assertReport(13, 78, "€1389.69");
            } finally {
                app.stop();
                if (stage != null) stage.close();
            }
            return null;
        });
        Platform.startup(() -> Platform.runLater(task));
        try {
            task.get(90, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private void assertReport(int events, int seats, String amount) {
        var metrics = stage.getScene().getRoot().lookupAll(".metric-value").stream()
                .map(node -> ((Label) node).getText()).toList();
        assertEquals(java.util.List.of(String.valueOf(events), String.valueOf(seats), amount), metrics);
    }

    private DialogPane dialog() {
        return Window.getWindows().stream().filter(Window::isShowing).map(w -> w.getScene().getRoot())
                .filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                .reduce((first, last) -> last).orElseThrow();
    }

    private void login(String email, String password) {
        ((TextField) stage.getScene().lookup(".text-field")).setText(email);
        ((PasswordField) stage.getScene().lookup(".password-field")).setText(password);
        click("Sign in");
    }

    private TableView<?> table() {
        return (TableView<?>) stage.getScene().lookup(".table-view");
    }

    // Keep processing FX callbacks, including nested confirmation windows, until the worker is idle.
    private void ready() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (app.busy()) {
            assertTrue(System.nanoTime() < deadline, "Storage timed out");
            var pulse = new javafx.animation.PauseTransition(javafx.util.Duration.millis(20));
            pulse.setOnFinished(e -> Platform.exitNestedEventLoop(pulse, null));
            pulse.play();
            Platform.enterNestedEventLoop(pulse);
        }
    }

    private void click(String text) {
        stage.getScene().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(b -> text.equals(b.getText())).findFirst().orElseThrow(() -> new AssertionError(text)).fire();
        ready();
    }

    private void snapshot(String name) throws Exception {
        saveImage(name, stage.getScene().snapshot(null));
    }

    private void modalSnapshot(String name, DialogPane pane) {
        try {
            saveImage(name, pane.getScene().snapshot(null));
        } catch (Exception ex) { throw new RuntimeException(ex); }
    }

    private void saveImage(String name, javafx.scene.image.WritableImage image) throws Exception {
        int width = (int) image.getWidth(), height = (int) image.getHeight();
        var output = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(output, "png", Files.createDirectories(Path.of("docs", "images")).resolve(name + ".png").toFile());
    }
}
