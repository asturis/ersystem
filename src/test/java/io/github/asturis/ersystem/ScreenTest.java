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

    @Test void walkthrough() throws Exception {
        var task = new FutureTask<Void>(() -> {
            try (var db = new SqliteRepository("jdbc:sqlite::memory:")) {
                var service = new ReservationService(db, db, db);
                stage = new Stage();
                new ReservationApp().show(stage, service);
                snapshot("login");
                Platform.runLater(() -> {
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
                });
                click("Create participant account");
                assertNotNull(db.authenticate("jamie", "ChosenPass!"));
                assertNull(db.authenticate("jamie", "Rose"));
                click("Participant");
                click("Sign in");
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
                Platform.runLater(() -> {
                    var pane = dialog();
                    ((ComboBox<?>) pane.lookup(".combo-box")).getSelectionModel().select(1);
                    modalSnapshot("reserve", pane);
                    Platform.runLater(() -> {
                        var confirmation = dialog();
                        modalSnapshot("confirmed", confirmation);
                        ((Button) confirmation.lookupButton(ButtonType.OK)).fire();
                    });
                    var confirm = pane.getButtonTypes().getLast();
                    ((Button) pane.lookupButton(confirm)).fire();
                });
                click("Reserve a seat");
                var booked = service.bookings().getFirst();
                assertEquals(Event.Ticket.Student, booked.ticket());
                assertEquals(2000, booked.cents());
                click("My bookings");
                snapshot("ticket");
                click("Sign out");
                login("Morgan", "Vale");
                snapshot("manager");
                assertEquals(4, ((TableView<?>) stage.getScene().lookup(".table-view")).getItems().size());
                click("Sign out");
                login("admin@example.com", "Organize21!");
                click("Accounts");
                snapshot("accounts");
                Platform.runLater(() -> {
                    var pane = dialog();
                    ((ComboBox<?>) pane.lookup(".combo-box")).getSelectionModel().select(1);
                    modalSnapshot("account", pane);
                    ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
                });
                click("+ Add account");
                click("Speakers");
                snapshot("speakers");
                Platform.runLater(() -> {
                    var pane = dialog();
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                    modalSnapshot("validation", pane);
                    ((TextField) pane.lookup(".text-field")).setText("Test speaker");
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                });
                click("+ Add speaker");
                assertEquals(12, service.speakers().size());
                click("Bookings");
                snapshot("bookings");
                click("Report");
                snapshot("report");
                assertReport(12, 79, "€1409.69");
                click("Events");
                Platform.runLater(() -> {
                    var pane = dialog();
                    modalSnapshot("editor", pane);
                    var fields = pane.lookupAll(".text-field").stream().filter(TextField.class::isInstance)
                            .map(TextField.class::cast).filter(f -> f.getText().isEmpty()).toList();
                    fields.get(0).setText("New event");
                    fields.get(1).setText("New hall");
                    pane.lookupAll(".combo-box").stream().filter(ComboBox.class::isInstance)
                            .map(ComboBox.class::cast).forEach(box -> box.getSelectionModel().selectFirst());
                    ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
                });
                click("+ Add event");
                assertEquals(13, service.events().size());
                click("Sign out");

                login("Morgan", "Vale");
                click("Bookings");
                ((TextField) stage.getScene().lookup(".text-field")).setText(booked.reference());
                var roster = (TableView<?>) stage.getScene().lookup(".table-view");
                assertEquals(1, roster.getItems().size());
                roster.getSelectionModel().selectFirst();
                Platform.runLater(() -> ((Button) dialog().lookupButton(ButtonType.OK)).fire());
                click("Cancel booking");
                assertTrue(roster.getItems().isEmpty());
                click("Report");
                assertTrue(service.events().stream().allMatch(event -> event.kind() == Event.Kind.Workshop));
                assertReport(5, 26, "€606.09");

                click("Sign out");
                login("admin@example.com", "Organize21!");
                click("Report");
                assertReport(13, 78, "€1389.69");
            } finally {
                if (stage != null) stage.close();
            }
            return null;
        });
        Platform.startup(task);
        task.get(60, TimeUnit.SECONDS);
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

    private void click(String text) {
        stage.getScene().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(b -> text.equals(b.getText())).findFirst().orElseThrow().fire();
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
