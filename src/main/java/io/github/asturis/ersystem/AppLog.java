package io.github.asturis.ersystem;

import java.io.IOException;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Application log. Technical details (stack traces, JDBC causes) go here, while users
 * see the short message from {@link Dialogs#explain}. Booking notices are recorded as an audit trail.
 */
final class AppLog {
    static final Logger LOG = Logger.getLogger("io.github.asturis.ersystem");

    private AppLog() {}

    /** Adds a rotating log file (two files of 1 MB) in the given folder. Console logging stays enabled. */
    static void writeTo(Path directory) {
        try {
            var file = new FileHandler(directory.resolve("ersystem-%g.log").toString(), 1_000_000, 2, true);
            file.setFormatter(new SimpleFormatter());
            LOG.addHandler(file);
        } catch (IOException | SecurityException ex) {
            LOG.log(Level.WARNING, "Logging to the console only. Could not open the log file.", ex);
        }
    }
}
