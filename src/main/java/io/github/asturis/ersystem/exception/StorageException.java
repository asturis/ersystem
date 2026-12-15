package io.github.asturis.ersystem.exception;

/** A technical database failure. Keeps the JDBC cause for the log and shows a safe message. */
public final class StorageException extends ReservationException {
    public StorageException(String message, Throwable cause) { super(message, cause); }
}
