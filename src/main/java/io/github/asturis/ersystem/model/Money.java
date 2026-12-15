package io.github.asturis.ersystem.model;

import java.math.BigDecimal;

/** Amounts are stored as whole cents, because a double cannot hold values such as 0.10 exactly. */
public final class Money {
    private Money() {}

    /** @return the amount with a euro sign, for example {@code €18.95}. */
    public static String format(long cents) {
        return "€" + plain(cents);
    }

    /** @return the amount as a plain decimal, for example {@code 18.95}, for CSV files and editors. */
    public static String plain(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }
}
