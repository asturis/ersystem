package io.github.asturis.ersystem;

import javafx.application.Application;

/** Plain main class, so the app also starts from a jar without the JavaFX launcher checks. */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        Application.launch(ReservationApp.class, args);
    }
}
