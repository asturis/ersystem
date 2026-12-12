package io.github.asturis.ersystem;

import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.util.*;
import java.util.function.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import java.time.format.DateTimeFormatter;

abstract class TableViews {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    private final Stage stage;
    private final FxJobs jobs;
    private Runnable reload = () -> {};

    TableViews(Stage stage, FxJobs jobs) {
        this.stage = stage;
        this.jobs = jobs;
    }

    final void refresh() { reload.run(); }

    static String when(Event event) {
        return DATE.format(event.data().start()) + " · " + event.data().minutes() + " min";
    }

    static Label label(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    final Button button(String text, String style, Runnable action) {
        var b = new Button(text);
        b.getStyleClass().add(style);
        b.setOnAction(e -> attempt(action));
        return b;
    }

    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            Dialogs.message(stage, "Couldn’t complete action", Dialogs.explain(ex), false);
        }
    }

    static <T> TableView<T> table() {
        var table = new TableView<T>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No matching records"));
        table.setFixedCellSize(46);
        VBox.setVgrow(table, Priority.ALWAYS);
        return table;
    }

    static <T> void column(TableView<T> table, String title, int width, Function<T,String> value) {
        var column = new TableColumn<T,String>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTooltip(empty || item == null || item.isBlank() ? null : new Tooltip(item));
            }
        });
        if (title.equals("Type") || title.equals("Ticket")) {
            column.setCellFactory(c -> new TableCell<>() {
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty || item == null ? null : label(item, "tag-" + item));
                }
            });
        }
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(value.apply(row.getValue())));
        table.getColumns().add(column);
    }

    final <T> Button selected(TableView<T> table, String text, String style, Consumer<T> action) {
        var b = button(text, style, () -> action.accept(table.getSelectionModel().getSelectedItem()));
        b.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        return b;
    }

    final void confirm(String question, Runnable action) {
        if (Dialogs.message(stage, question, "This action cannot be undone.", true)) {
            jobs.run(() -> { action.run(); return null; }, ignored -> reload.run());
        }
    }

    final <T> void list(VBox body, TableView<T> table, Supplier<List<T>> source, String prompt,
                          Function<T,String> keywords, List<String> options, BiPredicate<T,String> filter, Button... actions) {
        var search = new TextField();
        search.setPromptText(prompt);
        HBox.setHgrow(search, Priority.ALWAYS);
        var choice = new ComboBox<String>();
        choice.getItems().addAll(options);
        choice.getSelectionModel().selectFirst();
        var toolbar = new HBox(10, search);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        if (options.size() > 1) toolbar.getChildren().add(choice);
        var count = label("", "muted");
        List<T> rows = new ArrayList<>();
        Runnable apply = () -> {
            String term = search.getText().strip().toLowerCase(Locale.ROOT);
            table.getItems().setAll(rows.stream().filter(row -> keywords.apply(row).toLowerCase(Locale.ROOT).contains(term)
                    && filter.test(row, choice.getValue())).toList());
            count.setText(table.getItems().size() + " results");
        };
        reload = () -> jobs.run(source::get, data -> {
            rows.clear();
            rows.addAll(data);
            apply.run();
        });
        search.textProperty().addListener((o, a, b) -> apply.run());
        choice.valueProperty().addListener((o, previous, selected) -> apply.run());
        reload.run();
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bottom = new HBox(10, count, spacer);
        bottom.setAlignment(Pos.CENTER_LEFT);
        for (Button action : actions) {
            if (action.getText().startsWith("+")) toolbar.getChildren().add(action);
            else bottom.getChildren().add(action);
        }
        body.getChildren().addAll(toolbar, table, bottom);
    }

}
