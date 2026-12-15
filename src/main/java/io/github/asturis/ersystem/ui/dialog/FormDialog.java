package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

/**
 * Base class of all dialog forms (template method). A subclass supplies the fields and
 * {@link #prepare()}, which reads and validates the controls on the JavaFX thread and returns the
 * storage work. Errors appear under the fields and the dialog stays open with the input intact.
 *
 * @param <T> result of the storage work, passed to {@link #succeeded(Object)}
 */
public abstract class FormDialog<T> {
    protected final UiContext ui;

    protected FormDialog(UiContext ui) { this.ui = ui; }

    protected abstract String title();

    /** @return the text of the submit button. */
    protected abstract String action();

    protected abstract List<Node> fields();

    /**
     * Reads the controls and checks the input.
     * @return the work to run on the storage thread
     * @throws io.github.asturis.ersystem.exception.ValidationException for input the user must correct
     */
    protected abstract Callable<T> prepare();

    /** Called on the JavaFX thread after the work succeeded and the dialog closed. */
    protected void succeeded(T result) {}

    protected static Label caption(String text) { return new Label(text); }

    /** Opens the dialog. {@code afterSave} runs once the work succeeded, for example to reload a list. */
    public final void open(Runnable afterSave) {
        Dialog<ButtonType> dialog = Dialogs.create(ui.stage(), title());
        var pane = dialog.getDialogPane();
        var error = new Label();
        error.getStyleClass().add("error");
        error.setWrapText(true);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        var content = new VBox(7);
        content.getChildren().addAll(fields());
        content.getChildren().add(error);
        content.setPrefWidth(400);
        content.setPadding(new Insets(10));
        pane.setContent(content);
        var submit = new ButtonType(action(), ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(ButtonType.CANCEL, submit);
        var button = (Button) pane.lookupButton(submit);
        button.getStyleClass().add("primary");
        dialog.setOnCloseRequest(e -> { if (ui.jobs().busy()) e.consume(); });
        button.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            try {
                ui.jobs().submit(pane, prepare(), result -> {
                    dialog.setResult(submit);
                    succeeded(result);
                    afterSave.run();
                }, message -> {
                    error.setText(message);
                    pane.getScene().getWindow().sizeToScene();
                });
            } catch (RuntimeException ex) {
                error.setText(Dialogs.explain(ex));
                pane.getScene().getWindow().sizeToScene();
            }
        });
        dialog.show();
    }
}
