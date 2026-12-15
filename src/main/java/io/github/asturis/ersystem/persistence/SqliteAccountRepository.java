package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.repository.AccountQuery;
import io.github.asturis.ersystem.repository.AccountRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Stores accounts and salted password hashes in the {@code users} table. */
final class SqliteAccountRepository implements AccountRepository {
    /** Column list shared with the booking roster query. */
    static final String COLUMNS = "u.id user_id, u.first_name, u.last_name, u.email, u.login, u.role, u.scope";

    private final SqliteDatabase db;

    SqliteAccountRepository(SqliteDatabase db) { this.db = db; }

    /** Maps the user columns of a row to the subclass of its role. */
    static User read(ResultSet row) throws SQLException {
        String scope = row.getString("scope");
        return User.of(row.getInt("user_id"), row.getString("first_name"), row.getString("last_name"),
                row.getString("email"), row.getString("login"), User.Role.valueOf(row.getString("role")),
                scope == null ? null : Event.Kind.valueOf(scope));
    }

    @Override public boolean needsAdmin() {
        return db.query("SELECT 1 FROM users WHERE role = 'ADMINISTRATOR'", row -> true).isEmpty();
    }

    @Override public void createAdmin(String email, String password) {
        int created = db.update("""
                INSERT INTO users(first_name, last_name, email, password_hash, role)
                SELECT 'System', 'Administrator', ?, ?, 'ADMINISTRATOR'
                WHERE NOT EXISTS (SELECT 1 FROM users WHERE role = 'ADMINISTRATOR')
                """, User.normalizeEmail(email), Passwords.encode(password));
        if (created != 1) throw new AccessDeniedException("An administrator already exists. Sign in instead.");
    }

    @Override public void changePassword(int id, String password) {
        if (db.update("UPDATE users SET password_hash = ? WHERE id = ?", Passwords.encode(password), id) != 1)
            throw new ConflictException("This account no longer exists.");
    }

    @Override public Optional<User> findById(int id) {
        return first("u.id = ?", id);
    }

    @Override public Optional<User> findByEmail(String email) {
        return first("u.email = ?", email);
    }

    private Optional<User> first(String condition, Object value) {
        return db.query("SELECT " + COLUMNS + " FROM users u WHERE " + condition, SqliteAccountRepository::read, value)
                .stream().findFirst();
    }

    @Override public Optional<User> authenticate(String login, String password) {
        return db.query("SELECT " + COLUMNS + ", u.password_hash FROM users u WHERE coalesce(u.login, u.email) = ?",
                        row -> Passwords.matches(password, row.getString("password_hash")) ? read(row) : null, login)
                .stream().filter(java.util.Objects::nonNull).findFirst();
    }

    @Override public List<User> find(AccountQuery query) {
        return db.query("SELECT " + COLUMNS + """
                 FROM users u
                WHERE (? IS NULL OR u.role = ?)
                  AND (u.first_name || ' ' || u.last_name || ' ' || u.email || ' ' || coalesce(u.login, ''))
                      LIKE ? ESCAPE '\\'
                ORDER BY u.first_name, u.last_name
                """, SqliteAccountRepository::read, role(query.role()), role(query.role()),
                SqliteDatabase.contains(query.text()));
    }

    private static String role(User.Role role) { return role == null ? null : role.name(); }

    @Override public boolean loginTaken(String login, int exceptId) {
        return !db.query("SELECT 1 FROM users WHERE login = ? AND id <> ?", row -> true, login, exceptId).isEmpty();
    }

    @Override public int save(User user, String password) {
        if (!db.query("SELECT 1 FROM users WHERE email = ? AND id <> ?", row -> true, user.email(), user.id()).isEmpty())
            throw new ConflictException("This email is already registered.");
        String scope = user.scope() == null ? null : user.scope().name();
        if (user.id() == 0) {
            return db.insert("""
                    INSERT INTO users(first_name, last_name, email, login, password_hash, role, scope)
                    VALUES(?, ?, ?, ?, ?, ?, ?)
                    """, user.firstName(), user.lastName(), user.email(), user.login(), Passwords.encode(password),
                    user.role().name(), scope);
        }
        int changed = db.update("""
                UPDATE users SET first_name = ?, last_name = ?, email = ?, login = ?, role = ?, scope = ?,
                       password_hash = coalesce(?, password_hash)
                 WHERE id = ? AND role <> 'ADMINISTRATOR'
                """, user.firstName(), user.lastName(), user.email(), user.login(), user.role().name(), scope,
                password == null ? null : Passwords.encode(password), user.id());
        if (changed != 1) throw new ConflictException("This account no longer exists or is protected.");
        return user.id();
    }

    @Override public void delete(User user) {
        int held = db.query("SELECT count(*) FROM bookings WHERE participant_id = ?", row -> row.getInt(1), user.id())
                .getFirst();
        if (held > 0)
            throw new ConflictException("This account holds " + held + " booking(s). Cancel them before deleting it.");
        if (db.update("DELETE FROM users WHERE id = ? AND role <> 'ADMINISTRATOR'", user.id()) != 1)
            throw new ConflictException("The administrator account is protected.");
    }
}
