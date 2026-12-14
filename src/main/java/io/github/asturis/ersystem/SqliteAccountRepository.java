package io.github.asturis.ersystem;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Stores accounts and salted password hashes in the users table. */
final class SqliteAccountRepository implements AccountRepository {
    private static final String COLUMNS = "id,name,email,login,organizer,scope";
    private final SqliteDatabase db;

    SqliteAccountRepository(SqliteDatabase db) { this.db = db; }

    /** Maps the user columns of a row. Also used by the booking roster query. */
    static User user(ResultSet row) throws SQLException {
        String scope = row.getString("scope");
        return new User(row.getInt("id"), row.getString("name"), row.getString("email"), row.getString("login"),
                row.getBoolean("organizer"), scope == null ? null : Event.Kind.valueOf(scope));
    }

    @Override public boolean needsAdmin() {
        return db.query("SELECT 1 FROM users WHERE organizer=1 LIMIT 1", row -> true).isEmpty();
    }

    @Override public void createAdmin(String email, String password) {
        int created = db.update("""
                INSERT INTO users(name,email,password_hash,organizer)
                SELECT 'Administrator',?,?,1 WHERE NOT EXISTS (SELECT 1 FROM users WHERE organizer=1)
                """, email, Passwords.encode(password));
        if (created != 1) throw new AccessDenied("An administrator already exists. Sign in instead.");
    }

    @Override public void changePassword(int id, String password) {
        if (db.update("UPDATE users SET password_hash=? WHERE id=?", Passwords.encode(password), id) != 1)
            throw new Conflict("This account no longer exists.");
    }

    @Override public User findUser(int id) {
        return db.query("SELECT " + COLUMNS + " FROM users WHERE id=?", SqliteAccountRepository::user, id)
                .stream().findFirst().orElse(null);
    }

    @Override public User findByEmail(String email) {
        return db.query("SELECT " + COLUMNS + " FROM users WHERE email=?", SqliteAccountRepository::user, email)
                .stream().findFirst().orElse(null);
    }

    @Override public User authenticate(String login, String password) {
        return db.query("SELECT * FROM users WHERE coalesce(login,email)=?", r ->
                        Passwords.matches(password, r.getString("password_hash")) ? user(r) : null, login)
                .stream().filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override public List<User> accounts() {
        return db.query("SELECT " + COLUMNS + " FROM users ORDER BY name", SqliteAccountRepository::user);
    }

    @Override public void save(User user, String password) {
        if (!db.query("SELECT 1 FROM users WHERE email=? AND id<>?", r -> true, user.email(), user.id()).isEmpty())
            throw new Conflict("This email is already registered.");
        String scope = user.scope() == null ? null : user.scope().name();
        if (user.id() == 0) {
            db.update("INSERT INTO users(name,email,login,password_hash,scope,organizer) VALUES(?,?,?,?,?,0)",
                    user.name(), user.email(), user.login(), Passwords.encode(password), scope);
            return;
        }
        // A participant with tickets cannot become a manager, otherwise staff would hold bookings.
        int rows = db.update("""
                UPDATE users SET name=?,email=?,login=?,password_hash=coalesce(?,password_hash),scope=?
                WHERE id=? AND organizer=0 AND (? IS NULL OR NOT EXISTS
                  (SELECT 1 FROM bookings WHERE participant=users.id))
                """, user.name(), user.email(), user.login(),
                password == null ? null : Passwords.encode(password), scope, user.id(), scope);
        if (rows != 1) throw new Conflict("Only accounts without bookings can become managers.");
    }

    @Override public void delete(User user) {
        if (db.update("DELETE FROM users WHERE id=? AND organizer=0", user.id()) != 1)
            throw new Conflict("The administrator account is protected.");
    }
}
