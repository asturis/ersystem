package io.github.asturis.ersystem;

import java.sql.*;
import java.util.*;
import org.sqlite.SQLiteException;

/**
 * Owns one SQLite connection: schema versions, parameterized statements and error translation.
 * The three repositories share this connection, so their writes are serialized by FxJobs.
 */
final class SqliteDatabase implements AutoCloseable {
    static final int VERSION = 4;

    private final Connection db;
    private final SqliteAccountRepository accounts = new SqliteAccountRepository(this);
    private final SqliteScheduleRepository schedule = new SqliteScheduleRepository(this);
    private final SqliteBookingRepository bookings = new SqliteBookingRepository(this, schedule);

    SqliteDatabase(String url) throws SQLException {
        this(url, null);
    }

    /** Opens the file, applies outstanding migrations and, for a new demo database, inserts samples. */
    SqliteDatabase(String url, DemoData.Keys demo) throws SQLException {
        db = DriverManager.getConnection(url);
        try {
            update("PRAGMA foreign_keys = ON");
            db.setAutoCommit(false);
            migrate(demo);
            db.commit();
            db.setAutoCommit(true);
        } catch (SQLException | RuntimeException | Error ex) {
            try {
                if (!db.getAutoCommit()) db.rollback();
            } catch (SQLException failure) {
                ex.addSuppressed(failure);
            }
            try { db.close(); } catch (SQLException failure) { ex.addSuppressed(failure); }
            throw ex;
        }
    }

    SqliteAccountRepository accounts() { return accounts; }
    SqliteScheduleRepository schedule() { return schedule; }
    SqliteBookingRepository bookings() { return bookings; }

    /** The constructor commits schema changes, version markers and optional samples as one unit. */
    private void migrate(DemoData.Keys demo) {
        int version = query("PRAGMA user_version", r -> r.getInt(1)).getFirst();
        if (version > VERSION) throw new ReservationException("This database requires a newer ERSystem release.");
        // Version zero includes the original unversioned installation.
        if (version < 1) {
            createSchema();
            update("PRAGMA user_version = 1");
        }
        if (version < 2) {
            update("CREATE INDEX IF NOT EXISTS by_participant ON bookings(participant, id)");
            update("CREATE INDEX IF NOT EXISTS by_start ON events(start)");
            update("PRAGMA user_version = 2");
        }
        if (version < 3) {
            addAccounts();
            update("PRAGMA user_version = 3");
        }
        if (version < 4) {
            addDurations();
            update("PRAGMA user_version = 4");
        }
        if (version == 0 && demo != null) DemoData.populate(this, demo);
    }

    private void createSchema() {
        update("""
            CREATE TABLE IF NOT EXISTS users(
              id INTEGER PRIMARY KEY, name TEXT NOT NULL, email TEXT NOT NULL UNIQUE,
              password_hash TEXT NOT NULL, organizer INTEGER NOT NULL CHECK(organizer IN (0,1)))
            """);
        update("""
            CREATE TABLE IF NOT EXISTS speakers(
              id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE)
            """);
        update("""
            CREATE TABLE IF NOT EXISTS events(
              id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, venue TEXT NOT NULL,
              kind TEXT NOT NULL CHECK(kind IN ('Workshop','Lecture','Concert')), start TEXT NOT NULL,
              speaker_id INTEGER NOT NULL REFERENCES speakers(id),
              capacity INTEGER NOT NULL CHECK(capacity>0), cents INTEGER NOT NULL CHECK(cents>=0),
              UNIQUE(venue,start), UNIQUE(speaker_id,start))
            """);
        update("CREATE TABLE IF NOT EXISTS ticket_types(name TEXT PRIMARY KEY NOT NULL)");
        update("""
            CREATE TABLE IF NOT EXISTS bookings(
              id INTEGER PRIMARY KEY AUTOINCREMENT, participant INTEGER NOT NULL REFERENCES users(id),
              event_id INTEGER NOT NULL REFERENCES events(id), ticket TEXT NOT NULL REFERENCES ticket_types(name),
              price INTEGER NOT NULL CHECK(price>=0), UNIQUE(event_id,participant))
            """);
        update("""
            CREATE TRIGGER IF NOT EXISTS check_space BEFORE INSERT ON bookings
            WHEN (SELECT count(*) FROM bookings WHERE event_id=NEW.event_id)
                 >= (SELECT capacity FROM events WHERE id=NEW.event_id)
            BEGIN SELECT RAISE(ABORT,'event full'); END
            """);
        update("""
            CREATE TRIGGER IF NOT EXISTS check_capacity BEFORE UPDATE ON events
            WHEN NEW.capacity < (SELECT count(*) FROM bookings WHERE event_id=OLD.id)
            BEGIN SELECT RAISE(ABORT,'below bookings'); END
            """);
        for (var ticket : Event.Ticket.values())
            update("INSERT OR IGNORE INTO ticket_types VALUES(?)", ticket.name());
    }

    private void addAccounts() {
        // Existing personal accounts retain their email and password unless renamed.
        update("ALTER TABLE users ADD COLUMN login TEXT");
        update("CREATE UNIQUE INDEX unique_login ON users(login)");
        update("""
            ALTER TABLE users ADD COLUMN scope TEXT
            CHECK(scope IS NULL OR (organizer=0 AND scope IN ('Workshop','Lecture','Concert')))
            """);
    }

    private void addDurations() {
        update("ALTER TABLE events ADD COLUMN minutes INTEGER NOT NULL DEFAULT 60 CHECK(minutes BETWEEN 1 AND 1440)");
        // SQLite rechecks the interval inside the write, including concurrent edits.
        for (String action : List.of("INSERT", "UPDATE")) {
            update("""
                CREATE TRIGGER schedule_%s BEFORE %s ON events
                WHEN EXISTS (SELECT 1 FROM events e WHERE e.id <> NEW.id
                  AND (e.venue = NEW.venue COLLATE NOCASE OR e.speaker_id = NEW.speaker_id)
                  AND datetime(e.start) < datetime(NEW.start, '+' || NEW.minutes || ' minutes')
                  AND datetime(NEW.start) < datetime(e.start, '+' || e.minutes || ' minutes'))
                BEGIN SELECT RAISE(ABORT,'overlapping schedule'); END
                """.formatted(action, action));
        }
    }

    /** Converts one result row into a domain object. */
    interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    private PreparedStatement prepare(String sql, Object... args) throws SQLException {
        var statement = db.prepareStatement(sql);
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
     * Constraint failures become a {@link Conflict}; other JDBC errors a {@link StorageException}.
     */
    int update(String sql, Object... args) {
        try (var statement = prepare(sql, args)) {
            statement.execute();
            return statement.getUpdateCount();
        } catch (SQLException ex) {
            throw translate(ex);
        }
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

    private static ReservationException translate(SQLException ex) {
        if (ex instanceof SQLiteException sqlite) {
            switch (sqlite.getResultCode()) {
                case SQLITE_CONSTRAINT_FOREIGNKEY -> {
                    return new Conflict("A linked record is missing or still in use.", ex);
                }
                case SQLITE_CONSTRAINT_UNIQUE -> {
                    return new Conflict("This entry already exists. Refresh and check your input.", ex);
                }
                case SQLITE_CONSTRAINT_TRIGGER -> {
                    return new Conflict("The schedule or seat count conflicts with another record.", ex);
                }
                case SQLITE_CONSTRAINT_CHECK, SQLITE_CONSTRAINT_NOTNULL -> {
                    return new Conflict("Check the required fields and allowed values.", ex);
                }
                case SQLITE_BUSY, SQLITE_LOCKED -> {
                    return new StorageException("Database busy. Please retry.", ex);
                }
                default -> { }
            }
        }
        return new StorageException("Unable to save changes. Check database access.", ex);
    }

    @Override public void close() throws SQLException { db.close(); }
}
