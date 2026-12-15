package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.User;
import java.util.List;
import java.util.Optional;

/**
 * Storage contract for accounts and password hashes. Services depend on this interface, not on SQLite
 * (dependency inversion), so tests can pass an in-memory implementation. Implementations report
 * constraint violations as {@code ConflictException} and I/O failures as {@code StorageException}.
 */
public interface AccountRepository {
    /** @return true while no administrator exists, that is, on the first launch. */
    boolean needsAdmin();

    /** Creates the only administrator. Fails with {@code AccessDeniedException} if one exists. */
    void createAdmin(String email, String password);

    /** Replaces the password hash of an existing account. */
    void changePassword(int id, String password);

    Optional<User> findById(int id);

    Optional<User> findByEmail(String email);

    /** @return the account if the login (or the administrator's email) and password match. */
    Optional<User> authenticate(String login, String password);

    /** @return the accounts that match, sorted by name. */
    List<User> find(AccountQuery query);

    /** @return true if another account than {@code exceptId} already uses the login. */
    boolean loginTaken(String login, int exceptId);

    /**
     * Inserts (id 0) or updates an account. A null password on update keeps the existing hash.
     * @return the account id
     */
    int save(User user, String password);

    /** Deletes a participant or manager without bookings. */
    void delete(User user);
}
