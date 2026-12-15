package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.repository.AccountQuery;
import io.github.asturis.ersystem.ui.UiContext;
import io.github.asturis.ersystem.ui.dialog.AccountDialog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javafx.scene.control.Button;

/** Administrator only: participants, managers and their assigned event types. */
public final class AccountsPage extends ListPage<User> {
    private static final String ALL = "All roles";

    public AccountsPage(UiContext ui) { super(ui); }

    @Override public String description() { return "Manage participants and assign managers to an event type."; }

    @Override protected void defineColumns() {
        column("Name", 170, User::name);
        column("Email", 230, User::email);
        column("Login", 160, User::signInName);
        column("Role", 135, u -> u.role().toString());
        column("Assignment", 130, u -> u.scope() == null ? "—" : u.scope().toString());
    }

    @Override protected String searchPrompt() { return "Search by name, email or login"; }

    @Override protected List<String> filterOptions() {
        var options = new ArrayList<>(List.of(ALL));
        for (var role : User.Role.values()) options.add(role.toString());
        return options;
    }

    @Override protected List<User> load(String text, String filter) {
        var role = Arrays.stream(User.Role.values()).filter(r -> r.toString().equals(filter)).findFirst().orElse(null);
        return ui.services().accounts.find(new AccountQuery(text, role));
    }

    @Override protected List<Button> toolbarActions() {
        return List.of(button("+ Add account", "primary", () -> new AccountDialog(ui, null).open(this::reload)));
    }

    @Override protected List<Button> rowActions() {
        return List.of(
                forSelected("Delete", "danger", u -> confirm("Delete " + u.name() + "?", () -> ui.services().accounts.delete(u))),
                forSelected("Edit account", "secondary", u -> {
                    if (u.administrator()) throw new AccessDeniedException("The administrator account is protected.");
                    new AccountDialog(ui, u).open(this::reload);
                }));
    }
}
