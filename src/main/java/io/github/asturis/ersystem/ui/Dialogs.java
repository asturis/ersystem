package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.exception.ReservationException;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/** Shared window-modal layout for forms, confirmations and messages, and the user-facing error text. */
public final class Dialogs {
    private static final Logger LOG = Logger.getLogger(Dialogs.class.getName());

    private Dialogs() {}

    /**
     * Turns a failure into a message for the user. Expected business errors show their own text.
     * Technical failures, and business errors that wrap a JDBC cause, are written to the log.
     */
    public static String explain(Throwable failure) {
        if (failure instanceof ReservationException expected) {
            if (expected.getCause() != null) LOG.log(Level.WARNING, expected.getMessage(), expected);
            return expected.getMessage();
        }
        LOG.log(Level.SEVERE, "Unexpected failure", failure);
        return "An unexpected error occurred. Please try again.";
    }

    public static void style(List<String> stylesheets) {
        var url = Dialogs.class.getResource("/io/github/asturis/ersystem/style.css");
        if (url == null) LOG.warning("style.css is missing. Using the default JavaFX look.");
        else stylesheets.add(Objects.requireNonNull(url).toExternalForm());
    }

    /** @return an undecorated window-modal dialog that dims the main window while it is open. */
    public static <T> Dialog<T> create(Stage owner, String title) {
        var dialog = new Dialog<T>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initStyle(StageStyle.UNDECORATED);
        dialog.setTitle(title);
        var pane = dialog.getDialogPane();
        style(pane.getStylesheets());
        pane.setHeader(Ui.label(title, "modal-heading"));
        var root = owner.getScene().getRoot();
        dialog.setOnShowing(e -> root.setOpacity(.48));
        dialog.setOnHidden(e -> root.setOpacity(1));
        return dialog;
    }

    /** Shows information with an OK button and returns at once. */
    public static void message(Stage stage, String title, String detail) {
        build(stage, title, detail, false).show();
    }

    /** Asks before a destructive action. Cancel has the focus, so Enter does not delete by accident. */
    public static boolean confirm(Stage stage, String question) {
        return build(stage, question, "This action cannot be undone.", true)
                .showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private static Dialog<ButtonType> build(Stage stage, String title, String detail, boolean destructive) {
        Dialog<ButtonType> dialog = create(stage, title);
        var pane = dialog.getDialogPane();
        var text = new Label(detail);
        text.setWrapText(true);
        var content = new VBox(text);
        content.setPrefWidth(390);
        content.setPadding(new Insets(8, 10, 16, 10));
        pane.setContent(content);
        if (destructive) pane.getButtonTypes().add(ButtonType.CANCEL);
        pane.getButtonTypes().add(ButtonType.OK);
        var ok = (Button) pane.lookupButton(ButtonType.OK);
        ok.getStyleClass().add(destructive ? "danger" : "primary");
        if (destructive) {
            ok.setText("Confirm");
            ok.setDefaultButton(false);
            pane.lookupButton(ButtonType.CANCEL).requestFocus();
        }
        return dialog;
    }
}
