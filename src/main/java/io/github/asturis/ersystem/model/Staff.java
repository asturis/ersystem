package io.github.asturis.ersystem.model;

/** Intermediate level of the account hierarchy: staff see rosters and reports but hold no tickets. */
public abstract sealed class Staff extends User permits Administrator, Manager {
    protected Staff(int id, String firstName, String lastName, String email, String login) {
        super(id, firstName, lastName, email, login);
    }

    @Override public final boolean canBook() { return false; }

    @Override public final boolean staff() { return true; }
}
