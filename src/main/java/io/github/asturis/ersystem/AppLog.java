package io.github.asturis.ersystem;

import java.io.IOException;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Application log. Every class logs to a logger under {@code io.github.asturis.ersystem}, so one file
 * handler on that parent receives technical details (stack traces, JDBC causes) and the booking audit
 * trail, while users see only the short message from {@code Dialogs.explain}.
 */
public final class AppLog {
    public static final Logger ROOT = Logger.getLogger("io.github.asturis.ersystem");

    private AppLog() {}

    /** Adds a rotating log file (two files of 1 MB) in the folder. Console logging stays on. */
    public static void writeTo(Path directory) {
        try {
            var file = new FileHandler(directory.resolve("ersystem-%g.log").toString(), 1_000_000, 2, true);
            file.setFormatter(new SimpleFormatter());
            ROOT.addHandler(file);
        } catch (IOException | SecurityException ex) {
            ROOT.log(Level.WARNING, "Logging to the console only. Could not open the log file.", ex);
        }
    }
}
