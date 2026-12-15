package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.exception.ValidationException;
import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.control.PasswordField;

/** Lets the signed-in user replace their password after confirming the current one. */
public final class PasswordDialog extends FormDialog<Void> {
    private final PasswordField previous = new PasswordField();
    private final PasswordField replacement = new PasswordField();
    private final PasswordField repeat = new PasswordField();

    public PasswordDialog(UiContext ui) { super(ui); }

    @Override protected String title() { return "Change password"; }

    @Override protected String action() { return "Save password"; }

    @Override protected List<Node> fields() {
        return List.of(caption("Current password"), previous, caption("New password · at least 8 characters"),
                replacement, caption("Repeat new password"), repeat);
    }

    @Override protected Callable<Void> prepare() {
        String old = previous.getText(), next = replacement.getText();
        if (!next.equals(repeat.getText())) throw new ValidationException("The new passwords don’t match.");
        return () -> {
            ui.services().accounts.changePassword(old, next);
            return null;
        };
    }

    @Override protected void succeeded(Void ignored) {
        Dialogs.message(ui.stage(), "Password updated", "Use your new password at the next sign-in.");
    }
}
