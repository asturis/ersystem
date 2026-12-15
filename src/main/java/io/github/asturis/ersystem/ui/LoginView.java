package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.service.Services;
import io.github.asturis.ersystem.ui.dialog.AccountDialog;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Sign-in screen. On the first launch it creates the administrator instead. Also opens the demo. */
public final class LoginView {
    private final UiContext ui;
    private final Consumer<Services> signedIn;
    private final Consumer<User.Role> demo;

    /**
     * @param ui       context with the local services
     * @param signedIn receives the services once sign-in succeeded
     * @param demo     opens the demo workspace for a role
     */
    public LoginView(UiContext ui, Consumer<Services> signedIn, Consumer<User.Role> demo) {
        this.ui = ui;
        this.signedIn = signedIn;
        this.demo = demo;
    }

    public void show(boolean setup) {
        var accounts = ui.services().accounts;
        var login = new TextField();
        login.setPromptText(setup ? "Administrator email" : "Login or administrator email");
        var password = new PasswordField();
        password.setPromptText(setup ? "Password · at least 8 characters" : "Password");
        var confirm = new PasswordField();
        confirm.setPromptText("Repeat password");
        var notice = new Label();
        notice.setWrapText(true);
        notice.getStyleClass().add("error");
        notice.managedProperty().bind(notice.textProperty().isNotEmpty());
        var submit = new Button(setup ? "Create administrator" : "Sign in");
        submit.getStyleClass().add("primary");
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);
        var card = new VBox(12, Ui.label("ER   /   Event reservations", "brand"),
                Ui.label(setup ? "Set up local access" : "Sign in", "heading"), login, password);
        if (setup) card.getChildren().add(confirm);
        card.getChildren().addAll(notice, submit);
        submit.setOnAction(e -> {
            String identifier = login.getText(), secret = password.getText();
            if (setup && !secret.equals(confirm.getText())) {
                notice.setText("The passwords don’t match.");
                return;
            }
            ui.jobs().submit(card, () -> {
                if (setup) accounts.setup(identifier, secret);
                accounts.login(identifier, secret);
                return ui.services();
            }, session -> {
                password.clear();
                confirm.clear();
                signedIn.accept(session);
            }, notice::setText);
        });
        if (!setup) {
            var create = new Button("Create participant account");
            create.getStyleClass().add("link");
            create.setOnAction(e -> AccountDialog.registration(ui, assigned -> {
                login.setText(assigned);
                password.clear();
                password.requestFocus();
                notice.getStyleClass().remove("error");
                notice.setText("Account created. Your login is " + assigned + ".");
            }).open(() -> {}));
            card.getChildren().add(create);
        }
        var demos = new HBox(8);
        for (var role : User.Role.values()) {
            var shortcut = new Button(role.toString());
            shortcut.setOnAction(e -> {
                notice.setText("Opening demo…");
                demo.accept(role);
            });
            demos.getChildren().add(shortcut);
        }
        card.getChildren().addAll(new Separator(), Ui.label("Try a demo · separate from local data", "muted"), demos);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMaxSize(460, Region.USE_PREF_SIZE);
        card.getStyleClass().add("card");
        var root = new StackPane(card);
        root.getStyleClass().add("login");
        ui.stage().getScene().setRoot(root);
    }
}
