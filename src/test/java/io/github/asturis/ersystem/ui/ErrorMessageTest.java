package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.exception.StorageException;
import io.github.asturis.ersystem.exception.ValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Users see business messages as written and a generic text for programming errors. */
class ErrorMessageTest {
    @Test void expectedErrorsKeepTheirTextAndBugsGetAGenericMessage() {
        assertEquals("Enter a venue name.", Dialogs.explain(new ValidationException("Enter a venue name.")));
        assertEquals("Database busy. Please retry.",
                Dialogs.explain(new StorageException("Database busy. Please retry.", new java.sql.SQLException("locked"))));
        assertEquals("An unexpected error occurred. Please try again.", Dialogs.explain(new NullPointerException()));
    }
}
