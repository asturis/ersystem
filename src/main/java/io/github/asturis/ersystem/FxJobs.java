package io.github.asturis.ersystem;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.Cursor;
import javafx.scene.Parent;
import javafx.stage.Stage;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Serializes work on the SQLite connection. Task completion handlers run on the FX thread. */
final class FxJobs {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("ersystem-storage").factory());
    private final Stage stage;
    private boolean busy;
    private boolean stopped;

    FxJobs(Stage stage) { this.stage = stage; }

    boolean busy() { return busy; }

    <T> void run(Callable<T> work, Consumer<T> success) {
        submit(stage.getScene().getRoot(), work, success, error ->
                Dialogs.message(stage, "Couldn’t complete action", error, false));
    }

    <T> void submit(Parent root, Callable<T> work, Consumer<T> success, Consumer<String> failure) {
        if (!Platform.isFxApplicationThread() || busy || stopped)
            throw new IllegalStateException("Cannot schedule this action now.");
        busy = true;
        root.setDisable(true);
        root.setCursor(Cursor.WAIT);
        var task = new Task<T>() {
            @Override protected T call() throws Exception { return work.call(); }
        };
        Runnable release = () -> {
            root.setDisable(false);
            root.setCursor(Cursor.DEFAULT);
            busy = false;
        };
        task.setOnSucceeded(e -> {
            release.run();
            if (!stopped) success.accept(task.getValue());
        });
        task.setOnFailed(e -> {
            release.run();
            if (!stopped) failure.accept(Dialogs.explain(task.getException()));
        });
        worker.execute(task);
    }

    // Queue close after any in-flight write. No join or Future.get on the FX thread.
    void stop(Runnable close) {
        stopped = true;
        worker.execute(close);
        worker.shutdown();
    }
}
