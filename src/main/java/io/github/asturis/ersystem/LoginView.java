package io.github.asturis.ersystem;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.util.function.Consumer;

final class LoginView {
    private final Stage stage;
    private final FxJobs jobs;
    private final ReservationService local;
    private final Consumer<ReservationService> signedIn;
    private final Consumer<User.Role> demo;

    LoginView(Stage stage, FxJobs jobs, ReservationService local,
              Consumer<ReservationService> signedIn, Consumer<User.Role> demo) {
        this.stage = stage;
        this.jobs = jobs;
        this.local = local;
        this.signedIn = signedIn;
        this.demo = demo;
    }

    void show(boolean setup) {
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
        var card = new VBox(12, label("ER   /   Event reservations", "brand"),
                label(setup ? "Set up local access" : "Sign in", "heading"), login, password);
        if (setup) card.getChildren().add(confirm);
        card.getChildren().addAll(notice, submit);
        submit.setOnAction(e -> {
            String identifier = login.getText(), secret = password.getText();
            if (setup && !secret.equals(confirm.getText())) {
                notice.setText("The passwords don’t match.");
                return;
            }
            jobs.submit(card, () -> {
                if (setup) local.accounts.setup(identifier, secret);
                local.accounts.login(identifier, secret);
                return local;
            }, session -> {
                password.clear();
                confirm.clear();
                signedIn.accept(session);
            }, notice::setText);
        });
        if (!setup) {
            var create = new Button("Create participant account");
            create.getStyleClass().add("link");
            create.setOnAction(e -> new Forms(stage, local, jobs, () -> {}).account(null, assigned -> {
                login.setText(assigned);
                password.clear();
                password.requestFocus();
                notice.getStyleClass().remove("error");
                notice.setText("Account created. Your login is " + assigned + ".");
            }));
            card.getChildren().add(create);
        }
        var demos = new HBox(8);
        for (var role : User.Role.values()) {
            var shortcut = new Button(role.name());
            shortcut.setOnAction(e -> {
                notice.setText("Opening demo…");
                demo.accept(role);
            });
            demos.getChildren().add(shortcut);
        }
        card.getChildren().addAll(new Separator(), label("Try a demo · separate from local data", "muted"), demos);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setMaxSize(460, Region.USE_PREF_SIZE);
        card.getStyleClass().add("card");
        var root = new StackPane(card);
        root.getStyleClass().add("login");
        stage.getScene().setRoot(root);
    }

    private Label label(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
}
