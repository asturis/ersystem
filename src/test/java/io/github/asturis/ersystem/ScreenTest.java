package io.github.asturis.ersystem;

import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.persistence.SqliteDatabase;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives the real JavaFX screens. Runs with every <code>mvn test</code> on a machine with a display; it is skipped
 * on a headless machine or with <code>-Dscreens=false</code>. <code>-Dscreenshots=true</code> also refreshes the
 * illustrations in docs/images.
 */
@DisabledIfSystemProperty(named = "screens", matches = "false")
class ScreenTest {
    private static final boolean SAVE_SCREENSHOTS = Boolean.getBoolean("screenshots");

    private Stage stage;
    private final ReservationApp app = new ReservationApp();

    @BeforeAll static void startToolkit() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(), "no display: JavaFX screens cannot open");
        var started = new CountDownLatch(1);
        Platform.startup(started::countDown);
        Platform.setImplicitExit(false);
        assertTrue(started.await(20, TimeUnit.SECONDS));
    }

    @AfterAll static void stopToolkit() { Platform.exit(); }

    // Runs one scenario on the JavaFX thread with a fresh window, then closes it and its database.
    private void onFx(Callable<?> scenario) throws Exception {
        var task = new FutureTask<Void>(() -> {
            try {
                scenario.call();
            } finally {
                app.stop();
                if (stage != null) stage.close();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(90, TimeUnit.SECONDS);
    }

    private void open(SqliteDatabase db, boolean firstRun) {
        stage = new Stage();
        app.show(stage, db, firstRun);
    }

    private String error() { return ((Label) stage.getScene().lookup(".error")).getText(); }

    private java.util.List<String> menu() {
        return stage.getScene().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(b -> ((Button) b).getText()).toList();
    }

    @Test void setupRejectsMismatchedAndShortPasswords() throws Exception {
        onFx(() -> {
            open(new SqliteDatabase("jdbc:sqlite::memory:"), true);
            var fields = stage.getScene().getRoot().lookupAll(".password-field").stream()
                    .map(PasswordField.class::cast).toList();
            ((TextField) stage.getScene().lookup(".text-field")).setText("owner@example.com");
            fields.get(0).setText("OwnerPass!");
            fields.get(1).setText("OtherPass!");
            click("Create administrator");
            assertEquals("The passwords don’t match.", error());
            fields.forEach(f -> f.setText("short"));
            click("Create administrator");
            assertEquals("Use a password of at least 8 characters.", error());
            assertTrue(menu().contains("Create administrator"));
            fields.forEach(f -> f.setText("OwnerPass!"));
            click("Create administrator");
            assertTrue(menu().contains("Sign out"));
            return null;
        });
    }

    @Test void signInShowsScreensForEachRole() throws Exception {
        onFx(() -> {
            var db = new SqliteDatabase("jdbc:sqlite::memory:");
            var data = db.repositories();
            data.accounts().createAdmin("owner@example.com", "OwnerPass!");
            data.accounts().save(new Participant(0, "Pat", "Rice", "pat@example.com", "pat"), "PatPass123");
            data.accounts().save(new Manager(0, "Max", "Hale", "max@example.com", "max", Event.Kind.LECTURE), "MaxPass123");
            open(db, false);
            login("owner@example.com", "WrongPass!");
            assertEquals("Incorrect login or password.", error());
            assertTrue(menu().contains("Sign in"));
            login("owner@example.com", "OwnerPass!");
            assertTrue(menu().containsAll(java.util.List.of("Events", "Bookings", "Speakers", "Venues", "Accounts", "Report")));
            click("Sign out");
            login("MAX", "MaxPass123");
            assertTrue(menu().containsAll(java.util.List.of("Events", "Bookings", "Report")));
            assertFalse(menu().contains("Accounts"));
            click("Sign out");
            login("pat", "PatPass123");
            assertTrue(menu().containsAll(java.util.List.of("Events", "My bookings")));
            assertFalse(menu().contains("Report") || menu().contains("Bookings") || menu().contains("+ Add event"));
            return null;
        });
    }

    @Test void eventEditorKeepsInvalidInputForCorrection() throws Exception {
        onFx(() -> {
            var db = new SqliteDatabase("jdbc:sqlite::memory:");
            db.repositories().accounts().createAdmin("owner@example.com", "OwnerPass!");
            db.repositories().speakers().save(new Speaker(0, "Ada Brooks"));
            db.repositories().venues().save(new Venue(0, "Hall", 100));
            open(db, false);
            login("owner@example.com", "OwnerPass!");
            click("+ Add event");
            var pane = dialog();
            var fields = pane.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                    .map(TextField.class::cast).toList();
            var save = (Button) pane.lookupButton(pane.getButtonTypes().getLast());
            fields.get(0).setText("Night talk");
            pane.lookupAll(".combo-box").stream().map(ComboBox.class::cast)
                    .forEach(box -> box.getSelectionModel().selectFirst());
            var time = fields.stream().filter(f -> f.getText().equals("18:00")).findFirst().orElseThrow();
            time.setText("25:00");
            save.fire();
            assertEquals("Enter a time from 00:00 to 23:59.", ((Label) pane.lookup(".error")).getText());
            time.setText("18:00");
            var price = fields.stream().filter(f -> f.getText().equals("0.00")).findFirst().orElseThrow();
            price.setText("-5");
            save.fire();
            assertEquals("Enter a price in euros with up to two decimals.", ((Label) pane.lookup(".error")).getText());
            assertEquals("Night talk", fields.get(0).getText());
            price.setText("12.50");
            save.fire();
            ready();
            assertEquals(1, table().getItems().size());
            return null;
        });
    }

    @Test void walkthrough() throws Exception {
        onFx(() -> {
            var db = new SqliteDatabase("jdbc:sqlite::memory:");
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
            assertEquals(28, table.getItems().size(), "upcoming events only");
            var search = (TextField) stage.getScene().lookup(".text-field");
            search.setText("Wheel throwing");
            ready();
            assertEquals(1, table.getItems().size());
            search.clear();
            ready();
            var filter = (ComboBox<?>) stage.getScene().lookup(".combo-box");
            filter.getSelectionModel().selectLast();
            ready();
            assertEquals(26, table.getItems().size());
            filter.getSelectionModel().selectFirst();
            ready();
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
            assertEquals(Event.Ticket.STUDENT, booked.ticket());
            assertEquals(2000, booked.cents());
            snapshot("ticket");
            click("Sign out");
            click("Manager");
            snapshot("manager");
            assertEquals(12, ((TableView<?>) stage.getScene().lookup(".table-view")).getItems().size());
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
            assertEquals(22, table().getItems().size());
            click("Venues");
            snapshot("venues");
            click("+ Add venue");
            {
                var pane = dialog();
                modalSnapshot("venue", pane);
                ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
            }
            ready();
            assertEquals(16, table().getItems().size());
            click("Bookings");
            snapshot("bookings");
            click("Report");
            snapshot("report");
            assertReport(34, 522, "11%", "€10137.29");
            click("Events");
            click("+ Add event");
            {
                var pane = dialog();
                modalSnapshot("editor", pane);
                var fields = pane.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                        .map(TextField.class::cast).filter(f -> f.getText().isEmpty()).toList();
                fields.get(0).setText("New event");
                pane.lookupAll(".combo-box").stream().filter(ComboBox.class::isInstance)
                        .map(ComboBox.class::cast).forEach(box -> box.getSelectionModel().selectFirst());
                ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
            }
            ready();
            assertEquals(35, table().getItems().size());
            click("Sign out");

            click("Manager");
            click("Bookings");
            ((TextField) stage.getScene().lookup(".text-field")).setText(booked.reference());
            ready();
            var roster = (TableView<?>) stage.getScene().lookup(".table-view");
            assertEquals(1, roster.getItems().size());
            roster.getSelectionModel().selectFirst();
            Platform.runLater(() -> ((Button) dialog().lookupButton(ButtonType.OK)).fire());
            click("Cancel booking");
            assertTrue(roster.getItems().isEmpty());
            click("Report");
            assertReport(13, 112, "62%", "€2389.49");

            click("Sign out");
            click("Administrator");
            click("Report");
            assertReport(35, 521, "11%", "€10117.29");
            return null;
        });
    }

    private void assertReport(int events, int seats, String occupancy, String amount) {
        var metrics = stage.getScene().getRoot().lookupAll(".metric-value").stream()
                .map(node -> ((Label) node).getText()).toList();
        assertEquals(java.util.List.of(String.valueOf(events), String.valueOf(seats), occupancy, amount), metrics);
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
        if (!SAVE_SCREENSHOTS) return;
        int width = (int) image.getWidth(), height = (int) image.getHeight();
        var output = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(output, "png", Files.createDirectories(Path.of("docs", "images")).resolve(name + ".png").toFile());
    }
}
