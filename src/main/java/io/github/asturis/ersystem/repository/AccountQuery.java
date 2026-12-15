package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.User;

/**
 * Search and filter criteria for accounts, applied in SQL.
 *
 * @param text name, email or login; blank matches everything
 * @param role role to include, or null for all
 */
public record AccountQuery(String text, User.Role role) {
    public AccountQuery {
        text = text == null ? "" : text.strip();
    }

    public static AccountQuery all() { return new AccountQuery("", null); }
}
