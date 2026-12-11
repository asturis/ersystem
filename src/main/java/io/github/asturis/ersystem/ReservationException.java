package io.github.asturis.ersystem;

/** Expected business failures have messages suitable for display. */
class ReservationException extends IllegalStateException {
    ReservationException(String message) { super(message); }
    ReservationException(String message, Throwable cause) { super(message, cause); }
}

final class AccessDenied extends ReservationException {
    AccessDenied(String message) { super(message); }
}

final class Conflict extends ReservationException {
    Conflict(String message) { super(message); }
    Conflict(String message, Throwable cause) { super(message, cause); }
}

final class StorageException extends ReservationException {
    StorageException(String message, Throwable cause) { super(message, cause); }
}

final class ValidationException extends IllegalArgumentException {
    ValidationException(String message) { super(message); }
}
