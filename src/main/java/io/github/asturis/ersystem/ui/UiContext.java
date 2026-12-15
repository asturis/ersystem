package io.github.asturis.ersystem.ui;

import io.github.asturis.ersystem.service.Services;
import javafx.stage.Stage;

/** What every screen and dialog needs: the window, the services of the workspace and the worker. */
public record UiContext(Stage stage, Services services, FxJobs jobs) {
}
