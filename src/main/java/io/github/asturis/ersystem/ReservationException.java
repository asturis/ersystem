package io.github.asturis.ersystem;

/** Expected business failures have messages suitable for display. */
class ReservationException extends IllegalStateException {
    ReservationException(String message) { super(message); }
    ReservationException(String message, Throwable cause) { super(message, cause); }
}

/** The current session has no authority over the requested record. */
final class AccessDenied extends ReservationException {
    AccessDenied(String message) { super(message); }
}

/** A valid request conflicts with persisted state, such as a sold-out event. */
final class Conflict extends ReservationException {
    Conflict(String message) { super(message); }
    Conflict(String message, Throwable cause) { super(message, cause); }
}

/** Preserve the JDBC cause for diagnostics while exposing a safe message. */
final class StorageException extends ReservationException {
    StorageException(String message, Throwable cause) { super(message, cause); }
}

/** A correctable input error. The form stays open for another attempt. */
final class ValidationException extends IllegalArgumentException {
    ValidationException(String message) { super(message); }
}
