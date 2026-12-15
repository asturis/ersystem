package io.github.asturis.ersystem.exception;

/** A valid request clashes with stored data, for example a sold-out event or a taken time slot. */
public final class ConflictException extends ReservationException {
    public ConflictException(String message) { super(message); }

    public ConflictException(String message, Throwable cause) { super(message, cause); }
}
