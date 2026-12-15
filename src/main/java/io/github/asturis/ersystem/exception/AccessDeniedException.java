package io.github.asturis.ersystem.exception;

/** The signed-in account has no authority over the requested record or action. */
public final class AccessDeniedException extends ReservationException {
    public AccessDeniedException(String message) { super(message); }
}
