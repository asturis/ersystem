package io.github.asturis.ersystem;

/** One reserved seat. The price is the amount agreed at confirmation, in cents. */
record Booking(int id, User participant, Event event, Event.Ticket ticket, int cents) {
    static String reference(int id) { return "ER-%05d".formatted(id); }

    String reference() { return reference(id); }
}
