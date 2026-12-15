package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;

/** A presenter or performing group. The name is trimmed and must not be blank. */
public record Speaker(int id, String name) {
    public Speaker {
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) throw new ValidationException("Enter a speaker or performer name.");
        if (name.length() > 80) throw new ValidationException("Keep the name under 80 characters.");
    }

    @Override public String toString() { return name; }
}
