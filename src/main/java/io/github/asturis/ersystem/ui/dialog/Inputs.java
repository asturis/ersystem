package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.exception.ValidationException;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import javafx.scene.control.TextField;

/** Parses text fields into values and turns format errors into messages the user can act on. */
final class Inputs {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private Inputs() {}

    static int whole(String field, TextField input) {
        try {
            return Integer.parseInt(input.getText().strip());
        } catch (NumberFormatException ex) {
            throw new ValidationException(field + " must be a whole number.");
        }
    }

    static LocalTime time(TextField input) {
        try {
            return LocalTime.parse(input.getText().strip(), TIME);
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Enter a time from 00:00 to 23:59.");
        }
    }

    /** Accepts 12, 12.5 or 12,50 and returns whole cents. */
    static int cents(TextField input) {
        String amount = input.getText().strip().replace(',', '.');
        if (!amount.matches("[0-9]{1,5}([.][0-9]{1,2})?"))
            throw new ValidationException("Enter a price in euros with up to two decimals.");
        return new BigDecimal(amount).movePointRight(2).intValueExact();
    }
}
