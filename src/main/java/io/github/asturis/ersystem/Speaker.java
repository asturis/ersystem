package io.github.asturis.ersystem;

/** A presenter or performing group. The name is trimmed and must not be blank. */
record Speaker(int id, String name) {
    Speaker {
        name = name.strip();
        if (name.isBlank()) throw new ValidationException("Enter a speaker or performer name.");
    }

    @Override public String toString() { return name; }
}
