package io.github.asturis.ersystem;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.*;
import java.util.Objects;
import java.util.logging.Level;

/** Shared window-modal layout for forms, confirmations and errors. */
final class Dialogs {
    /**
     * Turns a failure into a message for the user. Expected business errors show their own text.
     * Technical failures, and business errors that wrap a JDBC cause, are written to the log.
     */
    static String explain(Throwable failure) {
        boolean expected = failure instanceof ValidationException || failure instanceof ReservationException;
        if (!expected) AppLog.LOG.log(Level.SEVERE, "Unexpected failure", failure);
        else if (failure.getCause() != null) AppLog.LOG.log(Level.WARNING, failure.getMessage(), failure);
        return expected ? failure.getMessage() : "An unexpected error occurred. Please try again.";
    }

    static void style(java.util.List<String> stylesheets) {
        try {
            var url = Objects.requireNonNull(Dialogs.class.getResource("style.css"), "Missing style.css");
            stylesheets.add(url.toExternalForm());
        } catch (RuntimeException ex) {
            AppLog.LOG.warning("Using default JavaFX controls. " + ex);
        }
    }

    static <T> Dialog<T> create(Stage owner, String title) {
        var dialog = new Dialog<T>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initStyle(StageStyle.UNDECORATED);
        dialog.setTitle(title);
        var pane = dialog.getDialogPane();
        style(pane.getStylesheets());
        var heading = new Label(title);
        heading.getStyleClass().add("modal-heading");
        pane.setHeader(heading);
        var root = owner.getScene().getRoot();
        dialog.setOnShowing(e -> root.setOpacity(.48));
        dialog.setOnHidden(e -> root.setOpacity(1));
        return dialog;
    }

    static boolean message(Stage stage, String title, String detail, boolean destructive) {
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
        if (!destructive) {
            dialog.show();
            return false;
        }
        return dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
}
