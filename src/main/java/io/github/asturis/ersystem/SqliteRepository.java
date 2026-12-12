package io.github.asturis.ersystem;

import java.sql.*;
import java.time.*;
import java.util.*;

final class SqliteRepository implements AccountRepository, ScheduleRepository, BookingRepository, AutoCloseable {
    private final Connection db;

    SqliteRepository(String url) throws SQLException {
        db = DriverManager.getConnection(url);
        try {
            update("PRAGMA foreign_keys = ON");
            db.setAutoCommit(false);
            migrate();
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

    private void migrate() {
        int version = query("PRAGMA user_version", r -> r.getInt(1)).getFirst();
        if (version > 4) throw new Conflict("This database requires a newer ERSystem release.");
        // Version zero includes the original unversioned installation.
        if (version < 1) {
            createSchema();
            update("PRAGMA user_version = 1");
        }
        if (version < 4) {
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
            if (version == 0 && query("SELECT id FROM users LIMIT 1", r -> r.getInt(1)).isEmpty()) seed();
        }
        if (version < 2) {
            update("CREATE INDEX IF NOT EXISTS by_participant ON bookings(participant, id)");
            update("CREATE INDEX IF NOT EXISTS by_start ON events(start)");
        }
        if (version < 3) {
            addAccounts();
            if (version < 2) DemoData.populate(this);
            update("PRAGMA user_version = 3");
        }
        if (version < 4) update("PRAGMA user_version = 4");
    }

    private void addAccounts() {
        // Existing personal accounts retain their email and password until edited.
        update("ALTER TABLE users ADD COLUMN login TEXT");
        update("CREATE UNIQUE INDEX unique_login ON users(login)");
        update("""
            ALTER TABLE users ADD COLUMN scope TEXT
            CHECK(scope IS NULL OR (organizer=0 AND scope IN ('Workshop','Lecture','Concert')))
            """);
        for (User u : accounts()) {
            if (u.email().equals("sam@example.com") && u.name().equals("Sam Lee")
                    || u.email().matches("guest[a-z]+@example\\.com") && u.email().equals(
                    "guest" + u.name().replace(" ", "").toLowerCase(Locale.ROOT) + "@example.com")) {
                String[] parts = u.name().split(" ", 2);
                if (parts.length == 2) save(new User(u.id(), u.name(), u.email(),
                        parts[0].toLowerCase(Locale.ROOT), false, null), u.email().equals("sam@example.com") ? "Lee" : null);
            }
        }
        if (accounts().stream().noneMatch(u -> u.email().equals("manager@example.com")))
            save(new User(0, "Morgan Vale", "manager@example.com", "morgan", false, Event.Kind.Workshop), "Vale");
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

    private void seed() {
        update("INSERT INTO users VALUES(NULL,?,?,?,1)", "Alex Reed", "admin@example.com", Passwords.encode("Organize21!"));
        update("INSERT INTO users VALUES(NULL,?,?,?,0)", "Sam Lee", "sam@example.com", Passwords.encode("Lee"));
        for (String name : List.of("Mila Woods", "Jonas Petrauskas", "North Quartet"))
            save(new Speaker(0, name));
        var day = LocalDate.now();
        var people = speakers();
        save(new Workshop(new Event.Details(0, "Printmaking studio", "Art Lab", day.plusDays(3).atTime(16, 0),
                people.get(1), 16, 2500, 0, 0)));
        save(new Lecture(new Event.Details(0, "Cities after dark", "Main Hall", day.plusDays(6).atTime(18, 30),
                people.get(0), 120, 1000, 0, 0)));
        save(new Concert(new Event.Details(0, "Strings at sunset", "Glass House", day.plusDays(9).atTime(20, 0),
                people.get(2), 400, 3500, 0, 0)));
    }

    User demoParticipant(String name, String email) {
        // Never attach generated bookings to an existing account with a matching address.
        if (!query("SELECT id FROM users WHERE email=?", r -> r.getInt(1), email).isEmpty()) return null;
        String[] parts = name.split(" ", 2);
        save(new User(0, name, email, parts[0].toLowerCase(Locale.ROOT), false, null), UUID.randomUUID().toString());
        return query("SELECT * FROM users WHERE email=?", this::user, email).getFirst();
    }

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

    private int update(String sql, Object... args) {
        try (var statement = prepare(sql, args)) {
            statement.execute();
            return statement.getUpdateCount();
        } catch (SQLException ex) {
            if (ex instanceof SQLiteException sqlite) {
                switch (sqlite.getResultCode()) {
                    case SQLITE_CONSTRAINT_FOREIGNKEY ->
                        throw new Conflict("A linked record is missing or still in use.", ex);
                    case SQLITE_CONSTRAINT_UNIQUE ->
                        throw new Conflict("This entry already exists. Refresh and check your input.", ex);
                    case SQLITE_CONSTRAINT_TRIGGER ->
                        throw new Conflict("The schedule or seat count conflicts with another record.", ex);
                    case SQLITE_CONSTRAINT_CHECK, SQLITE_CONSTRAINT_NOTNULL ->
                        throw new Conflict("Check the required fields and allowed values.", ex);
                    case SQLITE_BUSY, SQLITE_LOCKED ->
                        throw new StorageException("Database busy. Please retry.", ex);
                    default -> { }
                }
            }
            throw new StorageException("Unable to save changes. Check database access.", ex);
        }
    }

    private interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    private <T> List<T> query(String sql, Mapper<T> mapper, Object... args) {
        try (var statement = prepare(sql, args); var rows = statement.executeQuery()) {
            List<T> results = new ArrayList<>();
            while (rows.next()) results.add(mapper.read(rows));
            return results;
        } catch (SQLException ex) {
            throw new StorageException("Could not read the database.", ex);
        }
    }

    private User user(ResultSet row) throws SQLException {
        String scope = row.getString("scope");
        return new User(row.getInt("id"), row.getString("name"), row.getString("email"), row.getString("login"),
                row.getBoolean("organizer"), scope == null ? null : Event.Kind.valueOf(scope));
    }

    @Override public boolean needsAdmin() {
        return query("SELECT 1 FROM users WHERE organizer=1 LIMIT 1", row -> true).isEmpty();
    }

    @Override public void createAdmin(String email, String password) {
        if (update("""
                INSERT INTO users(name,email,password_hash,organizer)
                SELECT 'Administrator',?,?,1 WHERE NOT EXISTS (SELECT 1 FROM users WHERE organizer=1)
                """, email, Passwords.encode(password)) != 1)
            throw new AccessDenied("An administrator already exists. Sign in instead.");
    }

    @Override public void changePassword(int id, String password) {
        if (update("UPDATE users SET password_hash=? WHERE id=?", Passwords.encode(password), id) != 1)
            throw new Conflict("This account no longer exists.");
    }

    @Override public User findUser(int id) {
        return query("SELECT id,name,email,login,organizer,scope FROM users WHERE id=?", this::user, id)
                .stream().findFirst().orElse(null);
    }

    @Override public User authenticate(String login, String password) {
        return query("SELECT * FROM users WHERE coalesce(login,email)=?", r ->
                Passwords.matches(password, r.getString("password_hash")) ? user(r) : null, login)
                .stream().filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override public List<User> accounts() {
        return query("SELECT id,name,email,login,organizer,scope FROM users ORDER BY name", this::user);
    }

    @Override public void save(User user, String password) {
        if (!query("SELECT 1 FROM users WHERE email=? AND id<>?", r -> true, user.email(), user.id()).isEmpty())
            throw new Conflict("This email is already registered.");
        String scope = user.scope() == null ? null : user.scope().name();
        if (user.id() == 0) {
            update("INSERT INTO users(name,email,login,password_hash,scope,organizer) VALUES(?,?,?,?,?,0)",
                    user.name(), user.email(), user.login(), Passwords.encode(password), scope);
        } else {
            int rows = update("""
                UPDATE users SET name=?,email=?,login=?,password_hash=coalesce(?,password_hash),scope=?
                WHERE id=? AND organizer=0 AND (? IS NULL OR NOT EXISTS
                  (SELECT 1 FROM bookings WHERE participant=users.id))
                """, user.name(), user.email(), user.login(),
                    password == null ? null : Passwords.encode(password), scope, user.id(), scope);
            if (rows != 1) throw new Conflict("Only accounts without bookings can become managers.");
        }
    }

    @Override public void delete(User user) {
        if (update("DELETE FROM users WHERE id=? AND organizer=0", user.id()) != 1)
            throw new Conflict("The administrator account is protected.");
    }

    @Override public List<Speaker> speakers() {
        return query("SELECT * FROM speakers ORDER BY name", r -> new Speaker(r.getInt(1), r.getString(2)));
    }

    @Override public void save(Speaker speaker) {
        if (!query("SELECT 1 FROM speakers WHERE name=? AND id<>?", r -> true, speaker.name(), speaker.id()).isEmpty())
            throw new Conflict("A speaker with this name already exists.");
        if (speaker.id() == 0) update("INSERT INTO speakers(name) VALUES(?)", speaker.name());
        else update("UPDATE speakers SET name=? WHERE id=?", speaker.name(), speaker.id());
    }

    @Override public void delete(Speaker speaker) {
        update("DELETE FROM speakers WHERE id=?", speaker.id());
    }

    @Override public List<Event> events() {
        return query("""
            SELECT e.*, s.name, count(b.id) booked, coalesce(sum(b.price),0) revenue
            FROM events e JOIN speakers s ON s.id=e.speaker_id
            LEFT JOIN bookings b ON b.event_id=e.id GROUP BY e.id ORDER BY e.start
            """, r -> Event.Kind.valueOf(r.getString("kind")).create(new Event.Details(
                r.getInt("id"), r.getString("title"), r.getString("venue"), LocalDateTime.parse(r.getString("start")),
                new Speaker(r.getInt("speaker_id"), r.getString("name")), r.getInt("capacity"),
                r.getInt("cents"), r.getInt("booked"), r.getLong("revenue"), r.getInt("minutes"))));
    }

    @Override public void save(Event event) {
        var d = event.data();
        String sql = d.id() == 0
                ? "INSERT INTO events(title,venue,kind,start,speaker_id,capacity,cents,minutes,id) VALUES(?,?,?,?,?,?,?,?,?)"
                : "UPDATE events SET title=?,venue=?,kind=?,start=?,speaker_id=?,capacity=?,cents=?,minutes=? WHERE id=?";
        update(sql, d.title(), d.venue(), event.kind().name(), d.start().toString(), d.speaker().id(),
                d.capacity(), d.cents(), d.minutes(), d.id() == 0 ? null : d.id());
    }

    @Override public void delete(Event event) {
        update("DELETE FROM events WHERE id=?", event.data().id());
    }

    @Override public List<Booking> bookings(User viewer) {
        Map<Integer, Event> byId = new HashMap<>();
        for (Event event : events()) byId.put(event.data().id(), event);
        return query("""
            SELECT b.id ref,b.event_id,b.ticket,b.price,u.id,u.name,u.email,u.organizer,u.login,u.scope
            FROM bookings b JOIN users u ON u.id=b.participant
            JOIN events e ON e.id=b.event_id
            WHERE ?=1 OR e.kind=? OR (?=0 AND participant=?) ORDER BY b.id DESC
            """, r -> new Booking(r.getInt("ref"), user(r), byId.get(r.getInt("event_id")),
                Event.Ticket.valueOf(r.getString("ticket")), r.getInt("price")), viewer.administrator() ? 1 : 0,
                viewer.scope() == null ? null : viewer.scope().name(), viewer.staff() ? 1 : 0, viewer.id());
    }

    @Override public int reserve(User participant, Event event, Event.Ticket ticket) {
        var d = event.data();
        if (!query("SELECT 1 FROM bookings WHERE participant=? AND event_id=?", r -> true,
                participant.id(), d.id()).isEmpty())
            throw new Conflict("You already reserved this event.");
        // A second window may have changed the price or schedule since the dialog opened.
        int inserted = update("""
            INSERT INTO bookings(participant,event_id,ticket,price)
            SELECT ?,id,?,? FROM events WHERE id=? AND cents=? AND kind=? AND start=? AND title=? AND venue=?
              AND minutes=? AND speaker_id=? AND EXISTS (SELECT 1 FROM speakers WHERE id=speaker_id AND name=?)
            """, participant.id(), ticket.name(), event.price(ticket), d.id(), d.cents(), event.kind().name(),
                d.start().toString(), d.title(), d.venue(), d.minutes(), d.speaker().id(), d.speaker().name());
        if (inserted != 1) throw new Conflict("Event changed. Reopen Events to check the details.");
        return query("SELECT last_insert_rowid()", r -> r.getInt(1)).getFirst();
    }

    @Override public void cancel(Booking booking) {
        if (update("DELETE FROM bookings WHERE id=? AND participant=?", booking.id(), booking.participant().id()) != 1)
            throw new Conflict("This reservation is no longer available.");
    }

    @Override public void close() throws SQLException { db.close(); }
}
