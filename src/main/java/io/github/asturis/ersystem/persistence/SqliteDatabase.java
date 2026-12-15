package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.exception.ReservationException;
import io.github.asturis.ersystem.exception.StorageException;
import io.github.asturis.ersystem.repository.Repositories;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import org.sqlite.SQLiteException;

/**
 * Owns one SQLite connection: schema version, parameterized statements and error translation.
 * The repositories share this connection. In the application one worker thread uses it
 * ({@code FxJobs}); other connections to the same file wait for the write lock (busy timeout).
 */
public final class SqliteDatabase implements AutoCloseable {
    /** Schema version stored in {@code PRAGMA user_version}. */
    public static final int VERSION = 5;

    private final Connection connection;
    private final Repositories repositories;

    public SqliteDatabase(String url) throws SQLException {
        this(url, null);
    }

    /**
     * Opens the database and, for a new file, creates the schema and the optional demo data in one
     * transaction. If anything fails, the file is left exactly as it was.
     */
    public SqliteDatabase(String url, DemoData.Keys demo) throws SQLException {
        connection = DriverManager.getConnection(url);
        var events = new SqliteEventRepository(this);
        repositories = new Repositories(new SqliteAccountRepository(this), new SqliteSpeakerRepository(this),
                new SqliteVenueRepository(this), events, new SqliteBookingRepository(this));
        try {
            update("PRAGMA foreign_keys = ON");
            update("PRAGMA busy_timeout = 5000");
            connection.setAutoCommit(false);
            prepareSchema(demo);
            connection.commit();
            connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException ex) {
            try {
                if (!connection.getAutoCommit()) connection.rollback();
            } catch (SQLException failure) {
                ex.addSuppressed(failure);
            }
            try { connection.close(); } catch (SQLException failure) { ex.addSuppressed(failure); }
            throw ex;
        }
    }

    public Repositories repositories() { return repositories; }

    private void prepareSchema(DemoData.Keys demo) {
        int version = query("PRAGMA user_version", row -> row.getInt(1)).getFirst();
        if (version > VERSION)
            throw new ReservationException("This database requires a newer ERSystem release.");
        if (version > 0 && version < VERSION)
            throw new ReservationException("This database was created by a pre-release build (schema "
                    + version + "). Rename or delete events.db in the .ersystem folder to start again.");
        if (version == 0) {
            Schema.create(this);
            update("PRAGMA user_version = " + VERSION);
            if (demo != null) DemoData.populate(repositories, demo);
        }
    }

    /** Converts one result row into an object. */
    @FunctionalInterface
    interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    private PreparedStatement prepare(String sql, Object... args) throws SQLException {
        var statement = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        } catch (SQLException ex) {
            try { statement.close(); } catch (SQLException failure) { ex.addSuppressed(failure); }
            throw ex;
        }
    }

    /**
     * Executes one parameterized write and returns the number of changed rows.
     * Constraint failures become a {@link ConflictException}; other JDBC errors a {@link StorageException}.
     */
    int update(String sql, Object... args) {
        try (var statement = prepare(sql, args)) {
            statement.execute();
            return statement.getUpdateCount();
        } catch (SQLException ex) {
            throw translate(ex);
        }
    }

    /** Executes one INSERT and returns the new row id. */
    int insert(String sql, Object... args) {
        if (update(sql, args) != 1) throw new ConflictException("The record could not be stored. Refresh and try again.");
        return query("SELECT last_insert_rowid()", row -> row.getInt(1)).getFirst();
    }

    /** Executes one parameterized query and maps every row. */
    <T> List<T> query(String sql, Mapper<T> mapper, Object... args) {
        try (var statement = prepare(sql, args); var rows = statement.executeQuery()) {
            List<T> results = new ArrayList<>();
            while (rows.next()) results.add(mapper.read(rows));
            return results;
        } catch (SQLException ex) {
            throw new StorageException("Could not read the database.", ex);
        }
    }

    /** @return a LIKE pattern that matches the text anywhere. Wildcards typed by the user are escaped. */
    static String contains(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** @return "?,?,?" with one placeholder per value, for an IN list. */
    static String placeholders(int count) {
        return String.join(",", java.util.Collections.nCopies(Math.max(count, 1), "?"));
    }

    private static ReservationException translate(SQLException ex) {
        if (ex instanceof SQLiteException sqlite) {
            switch (sqlite.getResultCode()) {
                case SQLITE_CONSTRAINT_TRIGGER -> {
                    return new ConflictException(triggerMessage(ex.getMessage()), ex);
                }
                case SQLITE_CONSTRAINT_FOREIGNKEY -> {
                    return new ConflictException("A linked record is missing or still in use.", ex);
                }
                case SQLITE_CONSTRAINT_UNIQUE, SQLITE_CONSTRAINT_PRIMARYKEY -> {
                    return new ConflictException("This entry already exists. Refresh and check your input.", ex);
                }
                case SQLITE_CONSTRAINT_CHECK, SQLITE_CONSTRAINT_NOTNULL -> {
                    return new ConflictException("Check the required fields and allowed values.", ex);
                }
                case SQLITE_BUSY, SQLITE_LOCKED -> {
                    return new StorageException("Database busy. Please retry.", ex);
                }
                default -> { }
            }
        }
        return new StorageException("Unable to save changes. Check database access.", ex);
    }

    /** Triggers raise readable sentences. The driver puts them in the last pair of parentheses. */
    private static String triggerMessage(String driverMessage) {
        int open = driverMessage == null ? -1 : driverMessage.lastIndexOf('(');
        int close = driverMessage == null ? -1 : driverMessage.lastIndexOf(')');
        return open >= 0 && close > open ? driverMessage.substring(open + 1, close)
                : "The change conflicts with another record.";
    }

    @Override public void close() throws SQLException { connection.close(); }
}
