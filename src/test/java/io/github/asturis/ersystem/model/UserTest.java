package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Each role class answers its own permission questions. */
class UserTest {
    private static final User ADMIN = User.of(1, "System", "Administrator", "admin@example.com", null, User.Role.ADMINISTRATOR, null);
    private static final User MANAGER = User.of(2, "Morgan", "Vale", "m@example.com", "morgan", User.Role.MANAGER, Event.Kind.WORKSHOP);
    private static final User SAM = User.of(3, "Sam", "Lee", "SAM@Example.com ", "sam", User.Role.PARTICIPANT, null);

    @Test void factoryBuildsTheHierarchy() {
        assertInstanceOf(Administrator.class, ADMIN);
        assertInstanceOf(Staff.class, ADMIN);
        assertInstanceOf(Manager.class, MANAGER);
        assertInstanceOf(Staff.class, MANAGER);
        assertInstanceOf(Participant.class, SAM);
        assertFalse(SAM instanceof Staff);
    }

    @Test void rolesAnswerPermissions() {
        assertEquals(List.of(Area.EVENTS, Area.BOOKINGS, Area.SPEAKERS, Area.VENUES, Area.ACCOUNTS, Area.REPORT), ADMIN.areas());
        assertEquals(List.of(Area.EVENTS, Area.BOOKINGS, Area.REPORT), MANAGER.areas());
        assertEquals(List.of(Area.EVENTS, Area.MY_BOOKINGS), SAM.areas());
        assertTrue(SAM.canBook() && !MANAGER.canBook() && !ADMIN.canBook());
        assertTrue(MANAGER.manages(Event.Kind.WORKSHOP) && !MANAGER.manages(Event.Kind.CONCERT));
        assertTrue(ADMIN.manages(Event.Kind.CONCERT) && !SAM.manages(Event.Kind.LECTURE));
        assertEquals("Manager · Workshop", MANAGER.label());
        assertEquals("admin@example.com", ADMIN.signInName());
        assertEquals("sam", SAM.signInName());
    }

    @Test void valuesAreValidatedAndNormalized() {
        assertEquals("sam@example.com", SAM.email());
        assertEquals("Sam Lee", SAM.name());
        assertThrows(ValidationException.class, () -> new Manager(4, "No", "Scope", "n@example.com", "no", null));
        assertThrows(ValidationException.class, () -> new Participant(5, "R2", "D2", "r@example.com", "r2"));
        assertThrows(ValidationException.class, () -> new Participant(5, "Ann", "Lee", "not-an-email", "ann"));
        assertDoesNotThrow(() -> new Participant(6, "Žydrūnė", "O’Brien-Kalnė", "z@example.com", "žydrūnė"));
    }

    @Test void equalityComparesEveryStoredField() {
        var same = User.of(3, "Sam", "Lee", "sam@example.com", "sam", User.Role.PARTICIPANT, null);
        var promoted = User.of(3, "Sam", "Lee", "sam@example.com", "sam", User.Role.MANAGER, Event.Kind.LECTURE);
        assertEquals(SAM, same);
        assertEquals(SAM.hashCode(), same.hashCode());
        assertNotEquals(SAM, promoted);
    }
}
