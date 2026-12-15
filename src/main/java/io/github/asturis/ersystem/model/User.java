package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Base class of the account hierarchy: {@code User → Staff → Administrator, Manager} and
 * {@code User → Participant}. Each role answers permission questions itself ({@link #canBook()},
 * {@link #manages(Event.Kind)}, {@link #areas()}), so services and screens never compare role names.
 * Accounts are immutable; {@link #equals(Object)} compares every stored field, which lets the
 * account service notice when an administrator has changed the signed-in account.
 */
public abstract sealed class User permits Staff, Participant {
    public enum Role {
        ADMINISTRATOR("Administrator"), MANAGER("Manager"), PARTICIPANT("Participant");

        private final String label;

        Role(String label) { this.label = label; }

        @Override public String toString() { return label; }
    }

    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M} '’-]*");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final int id;
    private final String firstName;
    private final String lastName;
    private final String email;
    private final String login;

    protected User(int id, String firstName, String lastName, String email, String login) {
        this.id = id;
        this.firstName = name(firstName, "first");
        this.lastName = name(lastName, "last");
        this.email = normalizeEmail(email);
        this.login = login;
    }

    /** Factory used by the repository and the forms: picks the subclass for the stored role. */
    public static User of(int id, String firstName, String lastName, String email, String login,
                          Role role, Event.Kind scope) {
        return switch (role) {
            case ADMINISTRATOR -> new Administrator(id, firstName, lastName, email);
            case MANAGER -> new Manager(id, firstName, lastName, email, login, scope);
            case PARTICIPANT -> new Participant(id, firstName, lastName, email, login);
        };
    }

    /** Lower-cases and checks an address. Used for accounts and for the first administrator. */
    public static String normalizeEmail(String value) {
        String email = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches() || email.length() > 120)
            throw new ValidationException("Enter a valid email address.");
        return email;
    }

    private static String name(String value, String which) {
        String name = value == null ? "" : value.strip();
        if (!NAME.matcher(name).matches() || name.length() > 60)
            throw new ValidationException("Enter a " + which + " name using letters.");
        return name;
    }

    public final int id() { return id; }
    public final String firstName() { return firstName; }
    public final String lastName() { return lastName; }
    public final String name() { return firstName + " " + lastName; }
    public final String email() { return email; }

    /** @return the generated login, or null for the administrator, who signs in with the email. */
    public final String login() { return login; }

    /** @return the identifier typed on the sign-in screen. */
    public final String signInName() { return login == null ? email : login; }

    public abstract Role role();

    /** @return the areas this role may open, in menu order. */
    public abstract List<Area> areas();

    /** @return true if this account may reserve seats. */
    public abstract boolean canBook();

    /** @return true for staff, who see rosters and reports. */
    public abstract boolean staff();

    /** @return true if this account may edit events of the type and see their bookings. */
    public abstract boolean manages(Event.Kind kind);

    public boolean administrator() { return false; }

    /** @return the event type a manager is responsible for, otherwise null. */
    public Event.Kind scope() { return null; }

    /** @return the role text shown under the name in the sidebar. */
    public String label() { return role().toString(); }

    @Override public final boolean equals(Object other) {
        return other instanceof User user && user.getClass() == getClass() && id == user.id
                && firstName.equals(user.firstName) && lastName.equals(user.lastName)
                && email.equals(user.email) && Objects.equals(login, user.login)
                && scope() == user.scope();
    }

    @Override public final int hashCode() { return Objects.hash(id, email, login, role(), scope()); }

    @Override public String toString() { return name() + " (" + label() + ")"; }
}
