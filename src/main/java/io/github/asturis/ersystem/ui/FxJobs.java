package io.github.asturis.ersystem.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.Cursor;
import javafx.scene.Parent;
import javafx.stage.Stage;

/**
 * Runs database work on one background thread, so the window never freezes and all JDBC calls use the
 * connection in order. Completion handlers run back on the JavaFX thread.
 * <ul>
 *   <li>{@link #submit} is for writes: the form is disabled until the work finishes.</li>
 *   <li>{@link #query} is for searches while typing: nothing is disabled, and the caller ignores
 *       answers to older requests.</li>
 * </ul>
 */
public final class FxJobs {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("ersystem-storage").factory());
    private final Stage stage;
    private boolean busy;
    private int queries;
    private boolean stopped;

    public FxJobs(Stage stage) { this.stage = stage; }

    /** @return true while a write or a search is still running. */
    public boolean busy() { return busy || queries > 0; }

    /** A write started from the main window. Failures are shown in a message box. */
    public <T> void run(Callable<T> work, Consumer<T> success) {
        submit(stage.getScene().getRoot(), work, success,
                error -> Dialogs.message(stage, "Couldn’t complete action", error));
    }

    /** A write that disables {@code root} while it runs. Failure text goes to {@code failure}. */
    public <T> void submit(Parent root, Callable<T> work, Consumer<T> success, Consumer<String> failure) {
        if (!Platform.isFxApplicationThread() || busy || stopped)
            throw new IllegalStateException("Cannot schedule this action now.");
        busy = true;
        root.setDisable(true);
        root.setCursor(Cursor.WAIT);
        Runnable release = () -> {
            root.setDisable(false);
            root.setCursor(Cursor.DEFAULT);
            busy = false;
        };
        execute(work, release, success, failure);
    }

    /** A read that leaves the screen usable, for example a search while the user types. */
    public <T> void query(Callable<T> work, Consumer<T> success) {
        if (stopped) return;
        queries++;
        execute(work, () -> queries--, success, error -> Dialogs.message(stage, "Couldn’t load data", error));
    }

    private <T> void execute(Callable<T> work, Runnable release, Consumer<T> success, Consumer<String> failure) {
        var task = new Task<T>() {
            @Override protected T call() throws Exception { return work.call(); }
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

    /** Queues {@code close} after any work in progress. Never blocks the JavaFX thread. */
    public void stop(Runnable close) {
        stopped = true;
        worker.execute(close);
        worker.shutdown();
    }
}
