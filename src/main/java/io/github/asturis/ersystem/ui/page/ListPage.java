package io.github.asturis.ersystem.ui.page;

import io.github.asturis.ersystem.ui.Dialogs;
import io.github.asturis.ersystem.ui.Page;
import io.github.asturis.ersystem.ui.Ui;
import io.github.asturis.ersystem.ui.UiContext;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Base class of the list screens (template method): a search box, an optional filter, a table and
 * action buttons. Every change of the search text or filter sends a new query to the database through
 * {@link #load(String, String)}; answers to older queries are dropped, so fast typing never shows stale rows.
 *
 * @param <T> type of one table row
 */
public abstract class ListPage<T> implements Page {
    protected final UiContext ui;
    protected final TableView<T> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> filter = new ComboBox<>();
    private final Label count = Ui.label("", "muted");
    private int generation;

    protected ListPage(UiContext ui) {
        this.ui = ui;
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No matching records"));
        table.setFixedCellSize(46);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    protected abstract void defineColumns();

    protected abstract String searchPrompt();

    /** @return filter choices, the first being the default; empty for no filter box. */
    protected List<String> filterOptions() { return List.of(); }

    /**
     * Runs on the storage thread with the current search text and filter choice.
     * @return the rows to show
     */
    protected abstract List<T> load(String text, String filter);

    /** @return buttons placed next to the search box, such as "+ Add". */
    protected List<Button> toolbarActions() { return List.of(); }

    /** @return buttons placed under the table that act on the selected row. */
    protected List<Button> rowActions() { return List.of(); }

    /** @return an optional node between the search bar and the table, such as summary figures. */
    protected Node header() { return null; }

    /** Called on the JavaFX thread after new rows are shown. */
    protected void shown(List<T> rows) {}

    @Override public final void render(VBox body) {
        defineColumns();
        search.setPromptText(searchPrompt());
        HBox.setHgrow(search, Priority.ALWAYS);
        var toolbar = new HBox(10, search);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        var options = filterOptions();
        if (!options.isEmpty()) {
            filter.getItems().setAll(options);
            filter.getSelectionModel().selectFirst();
            if (options.size() > 1) toolbar.getChildren().add(filter);
        }
        toolbar.getChildren().addAll(toolbarActions());
        var bottom = new HBox(10, count, Ui.spacer());
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.getChildren().addAll(rowActions());
        search.textProperty().addListener((o, previous, text) -> reload());
        filter.valueProperty().addListener((o, previous, choice) -> reload());
        body.getChildren().add(toolbar);
        var header = header();
        if (header != null) body.getChildren().add(header);
        body.getChildren().addAll(table, bottom);
        reload();
    }

    /** Queries the database again with the current criteria. */
    public final void reload() {
        int request = ++generation;
        String text = search.getText(), choice = filter.getValue() == null ? "" : filter.getValue();
        ui.jobs().query(() -> load(text, choice), rows -> {
            if (request != generation) return;
            table.getItems().setAll(rows);
            count.setText(rows.size() + (rows.size() == 1 ? " result" : " results"));
            shown(rows);
        });
    }

    protected final void column(String title, int width, Function<T, String> value) {
        var column = new TableColumn<T, String>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(value.apply(row.getValue())));
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTooltip(empty || item == null || item.isBlank() ? null : new Tooltip(item));
            }
        });
        table.getColumns().add(column);
    }

    /** A column drawn as a coloured tag, styled by {@code tag-<value>} in the stylesheet. */
    protected final void tagColumn(String title, int width, Function<T, String> value) {
        var column = new TableColumn<T, String>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(value.apply(row.getValue())));
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || item == null ? null : Ui.label(item, "tag-" + item));
            }
        });
        table.getColumns().add(column);
    }

    protected final Button button(String text, String style, Runnable action) {
        var button = new Button(text);
        button.getStyleClass().add(style);
        button.setOnAction(e -> {
            try {
                action.run();
            } catch (RuntimeException ex) {
                Dialogs.message(ui.stage(), "Couldn’t complete action", Dialogs.explain(ex));
            }
        });
        return button;
    }

    /** A button that is enabled only while a row is selected and passes that row to the action. */
    protected final Button forSelected(String text, String style, Consumer<T> action) {
        var button = button(text, style, () -> action.accept(table.getSelectionModel().getSelectedItem()));
        button.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        return button;
    }

    /** Asks first, then runs the write on the storage thread and reloads the list. */
    protected final void confirm(String question, Runnable action) {
        if (Dialogs.confirm(ui.stage(), question)) {
            ui.jobs().run(() -> {
                action.run();
                return null;
            }, ignored -> reload());
        }
    }
}
