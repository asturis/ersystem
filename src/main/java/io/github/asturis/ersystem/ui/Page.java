package io.github.asturis.ersystem.ui;

import javafx.scene.layout.VBox;

/** One screen of the workspace. The workspace draws the menu and heading; the page fills the body. */
public interface Page {
    /** @return the line shown under the page heading. */
    String description();

    /** Adds the page controls to the body and starts loading its data. */
    void render(VBox body);
}
