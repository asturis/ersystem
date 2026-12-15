package io.github.asturis.ersystem.exception;

/**
 * Base class of the expected (logical) failures. Their messages are written for the user and are shown
 * as they are; technical details travel in the cause and go to the log.
 */
public class ReservationException extends RuntimeException {
    public ReservationException(String message) { super(message); }

    public ReservationException(String message, Throwable cause) { super(message, cause); }
}
