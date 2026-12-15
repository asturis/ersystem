package io.github.asturis.ersystem.model;

/** Work areas of the application. Each role lists the areas it may open, in menu order. */
public enum Area {
    EVENTS("Events"), BOOKINGS("Bookings"), MY_BOOKINGS("My bookings"), SPEAKERS("Speakers"),
    VENUES("Venues"), ACCOUNTS("Accounts"), REPORT("Report");

    private final String label;

    Area(String label) { this.label = label; }

    @Override public String toString() { return label; }
}
