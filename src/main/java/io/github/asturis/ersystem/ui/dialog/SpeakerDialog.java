package io.github.asturis.ersystem.ui.dialog;

import io.github.asturis.ersystem.model.Speaker;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.control.TextField;

/** Adds or renames a speaker or performer. */
public final class SpeakerDialog extends FormDialog<Void> {
    private final Speaker old;
    private final TextField name = new TextField();

    /** @param old the speaker to rename, or null to add one */
    public SpeakerDialog(UiContext ui, Speaker old) {
        super(ui);
        this.old = old;
    }

    @Override protected String title() { return old == null ? "Add speaker" : "Edit speaker"; }

    @Override protected String action() { return "Save speaker"; }

    @Override protected List<Node> fields() {
        if (old != null) name.setText(old.name());
        return List.of(caption("Speaker or performer"), name);
    }

    @Override protected Callable<Void> prepare() {
        var speaker = new Speaker(old == null ? 0 : old.id(), name.getText());
        return () -> {
            ui.services().speakers.save(speaker);
            return null;
        };
    }
}
