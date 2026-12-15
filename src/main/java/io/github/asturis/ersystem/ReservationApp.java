package io.github.asturis.ersystem;

import io.github.asturis.ersystem.exception.ReservationException;
import io.github.asturis.ersystem.exception.StorageException;
import io.github.asturis.ersystem.model.Area;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.persistence.DemoData;
import io.github.asturis.ersystem.persistence.SqliteDatabase;
import io.github.asturis.ersystem.service.Services;
import io.github.asturis.ersystem.ui.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.logging.Level;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * JavaFX entry point and composition root: the only class that knows both SQLite and the screens.
 * It opens the database, plugs the SQLite repositories into the services and switches screens.
 */
public final class ReservationApp extends Application {
    private final DemoData.Keys keys = DemoData.Keys.generate();
    private SqliteDatabase localDb;
    private SqliteDatabase demoDb;
    private Services local;
    private Throwable startupFailure;
    private Stage stage;
    private FxJobs jobs;
    private boolean setup;

    @Override public void init() {
        try {
            var directory = Path.of(System.getProperty("user.home"), ".ersystem");
            Files.createDirectories(directory);
            AppLog.writeTo(directory);
            localDb = new SqliteDatabase("jdbc:sqlite:" + directory.resolve("events.db"));
            setup = localDb.repositories().accounts().needsAdmin();
        } catch (Exception | LinkageError error) {
            startupFailure = error;
        }
    }

    @Override public void start(Stage window) {
        try {
            Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
                AppLog.ROOT.log(Level.SEVERE, "Uncaught error on the JavaFX thread", error);
                if (window.isShowing()) new Alert(Alert.AlertType.ERROR, "Unexpected error. Please reopen this view.").showAndWait();
                else Platform.exit();
            });
            if (startupFailure instanceof ReservationException known) throw known;
            if (startupFailure != null) throw new StorageException("Could not open the database.", startupFailure);
            show(window, localDb, setup);
        } catch (Exception | LinkageError ex) {
            AppLog.ROOT.log(Level.SEVERE, "Startup failed", ex);
            try {
                new Alert(Alert.AlertType.ERROR, "Startup failed. " + Dialogs.explain(ex)).showAndWait();
            } finally {
                Platform.exit();
            }
        }
    }

    /** Wires the services to one database and records every booking notice in the log. */
    static Services services(SqliteDatabase db) {
        var services = new Services(db.repositories());
        services.bookings.subscribe(notice -> AppLog.ROOT.info(notice.describe()));
        return services;
    }

    /** Shows the sign-in screen for a database. Also used by the screen tests. */
    void show(Stage window, SqliteDatabase db, boolean firstRun) {
        stage = window;
        localDb = db;
        local = services(db);
        setup = firstRun;
        jobs = new FxJobs(stage);
        var scene = new Scene(new StackPane(), 1210, 760);
        Dialogs.style(scene.getStylesheets());
        stage.setScene(scene);
        stage.setMinWidth(1040);
        stage.setMinHeight(590);
        login();
        stage.show();
    }

    private void login() {
        stage.setTitle("ERSystem  •  Event Reservation System");
        new LoginView(new UiContext(stage, local, jobs), session -> {
            setup = false;
            workspace(session);
        }, this::demo).show(setup);
    }

    private void demo(User.Role role) {
        jobs.run(() -> {
            if (demoDb == null) demoDb = new SqliteDatabase("jdbc:sqlite::memory:", keys);
            var session = services(demoDb);
            switch (role) {
                case ADMINISTRATOR -> session.accounts.login("admin@example.com", keys.admin());
                case MANAGER -> session.accounts.login("morgan", keys.manager());
                case PARTICIPANT -> session.accounts.login("sam", keys.participant());
            }
            return session;
        }, this::workspace);
    }

    private void workspace(Services session) {
        boolean demo = session != local;
        stage.setTitle(demo ? "ERSystem  •  Demo session" : "ERSystem  •  Local data");
        new Workspace(new UiContext(stage, session, jobs), this::login, demo).navigate(Area.EVENTS);
    }

    boolean busy() { return jobs.busy(); }

    @Override public void stop() {
        if (jobs == null) closeDatabases();
        else jobs.stop(this::closeDatabases);
    }

    private void closeDatabases() {
        try (var primary = localDb; var samples = demoDb) {
            // try-with-resources closes both, even if one close fails.
        } catch (SQLException ex) {
            AppLog.ROOT.log(Level.WARNING, "Could not close the database", ex);
        }
    }
}
