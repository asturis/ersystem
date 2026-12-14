package io.github.asturis.ersystem;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.logging.Level;

/** JavaFX entry point. Opens the local database, wires services to repositories and switches screens. */
public final class ReservationApp extends Application {
    private SqliteDatabase localDb;
    private SqliteDatabase demoDb;
    private final DemoData.Keys keys = DemoData.Keys.generate();
    private ReservationService local;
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
            setup = localDb.accounts().needsAdmin();
        } catch (Exception | LinkageError error) {
            startupFailure = error;
        }
    }

    @Override public void start(Stage window) {
        try {
            Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
                AppLog.LOG.log(Level.SEVERE, "Uncaught error on the JavaFX thread", error);
                if (window.isShowing()) {
                    new Alert(Alert.AlertType.ERROR, "Unexpected error. Please reopen this view.").showAndWait();
                } else Platform.exit();
            });
            if (startupFailure != null) throw new StorageException("Could not open the database.", startupFailure);
            show(window, localDb, setup);
        } catch (Exception | LinkageError ex) {
            AppLog.LOG.log(Level.SEVERE, "Startup failed", ex);
            try {
                new Alert(Alert.AlertType.ERROR, "Startup failed. " + Dialogs.explain(ex)).showAndWait();
            } finally {
                Platform.exit();
            }
        }
    }

    /** Wires the services to one database. Dependency inversion: services only see the interfaces. */
    static ReservationService services(SqliteDatabase db) {
        var services = new ReservationService(db.accounts(), db.schedule(), db.bookings());
        services.bookings.subscribe(notice -> AppLog.LOG.info(notice.describe()));
        return services;
    }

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
        new LoginView(stage, jobs, local, session -> {
            setup = false;
            workspace(session);
        }, this::demo).show(setup);
    }

    private void demo(User.Role role) {
        jobs.run(() -> {
            if (demoDb == null) demoDb = new SqliteDatabase("jdbc:sqlite::memory:", keys);
            var session = services(demoDb);
            switch (role) {
                case Administrator -> session.accounts.login("admin@example.com", keys.admin());
                case Manager -> session.accounts.login("Morgan", keys.manager());
                case Participant -> session.accounts.login("Sam", keys.participant());
            }
            return session;
        }, this::workspace);
    }

    private void workspace(ReservationService session) {
        boolean demo = session != local;
        stage.setTitle(demo ? "ERSystem  •  Demo session" : "ERSystem  •  Local data");
        new Workspace(stage, session, jobs, this::login, demo).navigate("Events");
    }

    boolean busy() { return jobs.busy(); }

    @Override public void stop() {
        if (jobs == null) closeDatabases();
        else jobs.stop(this::closeDatabases);
    }

    private void closeDatabases() {
        try (var primary = localDb; var samples = demoDb) {
            // Closing both resources also handles a failure in one close operation.
        } catch (SQLException ex) {
            AppLog.LOG.log(Level.WARNING, "Could not close the database", ex);
        }
    }
}
