package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.exception.ValidationException;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.repository.AccountQuery;
import io.github.asturis.ersystem.repository.AccountRepository;
import java.util.List;
import java.util.Locale;

/**
 * Owns the signed-in identity, registration and account administration. Every protected call reloads
 * the account, so a role taken away by the administrator stops working at once.
 */
public final class AccountService {
    static final int MIN_PASSWORD = 8;

    private final AccountRepository users;
    private volatile User current;

    public AccountService(AccountRepository users) { this.users = users; }

    public boolean needsAdmin() { return users.needsAdmin(); }

    /** Creates the administrator on the first launch. */
    public void setup(String email, String password) {
        checkPassword(password);
        users.createAdmin(User.normalizeEmail(email), password);
    }

    /** @return the account shown in the sidebar, or null when signed out. */
    public User current() { return current; }

    public void login(String login, String password) {
        current = null;
        current = users.authenticate(login.strip().toLowerCase(Locale.ROOT), password)
                .orElseThrow(() -> new ValidationException("Incorrect login or password."));
    }

    public void logout() { current = null; }

    public void changePassword(String previous, String replacement) {
        var user = signedIn();
        checkPassword(replacement);
        if (!users.authenticate(user.signInName(), previous).map(user::equals).orElse(false))
            throw new ValidationException("The current password is incorrect.");
        users.changePassword(user.id(), replacement);
    }

    /** Self-registration of a participant. @return the generated login */
    public String register(String first, String last, String email, String password) {
        return save(0, first, last, email, null, password);
    }

    /**
     * Administrator adds or edits a participant or manager. A blank password on edit keeps the old one.
     * @param scope the event type of a manager, or null for a participant
     * @return the login of the account
     */
    public String manageAccount(int id, String first, String last, String email, Event.Kind scope, String password) {
        var admin = requireAdmin();
        if (id == admin.id()) throw new AccessDeniedException("The administrator account is protected.");
        return save(id, first, last, email, scope, password);
    }

    private String save(int id, String first, String last, String email, Event.Kind scope, String password) {
        boolean keepPassword = id != 0 && password.isEmpty();
        if (!keepPassword) checkPassword(password);
        User old = id == 0 ? null : users.findById(id).orElseThrow(() -> new ValidationException("This account no longer exists."));
        String login = login(old, first == null ? "" : first.strip(), id);
        var role = scope == null ? User.Role.PARTICIPANT : User.Role.MANAGER;
        users.save(User.of(id, first, last, email, login, role, scope), keepPassword ? null : password);
        return login;
    }

    /**
     * Login = first name in lower case, plus 2, 3, ... if it is taken. An edit that keeps the first
     * name keeps the login, so a namesake leaving or a new surname never renames an account.
     */
    private String login(User old, String first, int id) {
        if (old != null && old.firstName().equalsIgnoreCase(first)) return old.login();
        String base = first.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        String login = base;
        for (int suffix = 2; users.loginTaken(login, id); suffix++) login = base + suffix;
        return login;
    }

    private static void checkPassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD)
            throw new ValidationException("Use a password of at least " + MIN_PASSWORD + " characters.");
    }

    public List<User> find(AccountQuery query) {
        requireAdmin();
        return users.find(query);
    }

    public void delete(User account) {
        requireAdmin();
        users.delete(account);
    }

    /** @return the signed-in account after checking it still exists unchanged. */
    public User signedIn() {
        var user = current;
        if (user == null) throw new AccessDeniedException("Sign in first.");
        if (!users.findById(user.id()).map(user::equals).orElse(false))
            throw new AccessDeniedException("Account permissions changed. Sign out and sign in again.");
        return user;
    }

    public User requireAdmin() {
        var user = signedIn();
        if (!user.administrator()) throw new AccessDeniedException("Administrator access required.");
        return user;
    }

    public User requireStaff() {
        var user = signedIn();
        if (!user.staff()) throw new AccessDeniedException("Staff access required.");
        return user;
    }
}
