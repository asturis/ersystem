package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.exception.ValidationException;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.Region;

/**
 * Account form in two modes: self-registration of a participant on the sign-in screen, and
 * administration, where the administrator also picks the role and the manager's event type.
 */
public final class AccountDialog extends FormDialog<String> {
    private final User old;
    private final Consumer<String> registered;
    private final TextField first = new TextField();
    private final TextField last = new TextField();
    private final TextField email = new TextField();
    private final ComboBox<String> access = new ComboBox<>();
    private final PasswordField password = new PasswordField();
    private final PasswordField confirmation = new PasswordField();

    /** Administration mode. @param old the account to edit, or null to add one */
    public AccountDialog(UiContext ui, User old) {
        this(ui, old, null);
    }

    /** Registration mode. @param registered receives the generated login */
    public static AccountDialog registration(UiContext ui, Consumer<String> registered) {
        return new AccountDialog(ui, null, registered);
    }

    private AccountDialog(UiContext ui, User old, Consumer<String> registered) {
        super(ui);
        this.old = old;
        this.registered = registered;
    }

    private boolean registration() { return registered != null; }

    @Override protected String title() {
        return registration() ? "Participant account" : old == null ? "Add account" : "Edit account";
    }

    @Override protected String action() { return old == null ? "Create account" : "Save account"; }

    @Override protected List<Node> fields() {
        if (old != null) {
            first.setText(old.firstName());
            last.setText(old.lastName());
            email.setText(old.email());
        }
        access.getItems().add("Participant");
        for (var kind : Event.Kind.values()) access.getItems().add("Manager · " + kind);
        access.getSelectionModel().select(old == null || old.scope() == null ? 0 : old.scope().ordinal() + 1);
        password.setPromptText(old == null ? "At least 8 characters" : "Leave blank to keep the current password");
        confirmation.setPromptText("Repeat password");
        var hint = new Label("The login is the first name, plus a number if it is taken.");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.getStyleClass().add("muted");
        var nodes = new ArrayList<Node>(List.of(caption("First name"), first, caption("Last name"), last,
                caption("Email"), email));
        if (!registration()) nodes.addAll(List.of(caption("Role and assigned event type"), access));
        nodes.addAll(List.of(caption(old == null ? "Password" : "New password (optional)"), password,
                caption("Confirm password"), confirmation, hint));
        return nodes;
    }

    @Override protected Callable<String> prepare() {
        if (!password.getText().equals(confirmation.getText()))
            throw new ValidationException("The passwords don’t match. Please try again.");
        String given = first.getText(), family = last.getText(), address = email.getText(), secret = password.getText();
        int index = access.getSelectionModel().getSelectedIndex();
        Event.Kind scope = index <= 0 ? null : Event.Kind.values()[index - 1];
        var accounts = ui.services().accounts;
        if (registration()) return () -> accounts.register(given, family, address, secret);
        int id = old == null ? 0 : old.id();
        return () -> accounts.manageAccount(id, given, family, address, scope, secret);
    }

    @Override protected void succeeded(String login) {
        if (registered != null) registered.accept(login);
    }
}
