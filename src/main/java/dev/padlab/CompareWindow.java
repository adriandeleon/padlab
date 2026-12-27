package dev.padlab;

import atlantafx.base.theme.Styles;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Saves a controller's results, and shows two sets of them side by side. */
public final class CompareWindow {

    /** @param entry the saved test, or null for the results so far, which aren't saved */
    private record Choice(SavedTest test, TestHistory.Entry entry) {
        @Override
        public String toString() {
            if (entry == null) return "Now, not saved";
            return test.time().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT))
                    + (test.note().isEmpty() ? "" : "  " + test.note());
        }
    }

    private final Stage stage = new Stage(StageStyle.EXTENDED);
    private final TestHistory history;
    private final TestReport report;
    private final GamepadState pad;

    private final ComboBox<Choice> before = new ComboBox<>(), after = new ComboBox<>();
    private final Button delete = new Button("Delete the \"Before\" test…"), copy = new Button("Copy comparison");
    private final Label summary = new Label(), message = new Label();
    private final GridPane table = new GridPane(16, 8);
    private final TextField note = new TextField();
    private final Button save = new Button("Save these results");
    private Comparison comparison;
    private boolean filling;

    /** @param report the results so far of the controller, as they are now */
    public static void show(Window owner, TestHistory history, TestReport report) {
        new CompareWindow(owner, history, report);
    }

    private CompareWindow(Window owner, TestHistory history, TestReport report) {
        this.history = history;
        this.report = report;
        pad = report.pad();

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Compare tests");
        stage.getIcons().setAll(AppInfo.icons());
        HeaderBar.setSystemColorScheme(stage, ColorScheme.DARK);
        Label title = new Label("Compare tests: " + pad.name());
        title.getStyleClass().add(Styles.TEXT_BOLD);
        HeaderBar header = new HeaderBar();
        header.setCenter(title);
        header.setPadding(new Insets(4, 8, 4, 8));

        // Saving
        SavedTest now = SavedTest.of(report, "");
        note.setPromptText("Note, such as \"before cleaning the left stick\"");
        HBox.setHgrow(note, Priority.ALWAYS);
        save.getStyleClass().add(Styles.ACCENT);
        save.setOnAction(e -> save());
        note.setOnAction(e -> save());
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);
        message.setText(history.justSaved(now) != null ? "These results are already saved."
                : now.hasResults() ? "Two controllers of the same model share this list, so say which one it is in the note."
                : "Nothing has been tested yet. Close this, run some tests, and come back to save or compare them.");
        message.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);

        // Comparing
        for (ComboBox<Choice> c : List.of(before, after)) {
            c.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(c, Priority.ALWAYS);
            c.setPrefWidth(200);
            c.valueProperty().addListener((obs, was, is) -> {
                if (!filling) compare();
            });
        }
        before.setPromptText("No saved tests");
        delete.setOnAction(e -> delete());
        HBox choices = new HBox(8, new Label("Before"), before, new Label("After"), after);
        choices.setAlignment(Pos.CENTER_LEFT);
        summary.getStyleClass().add(Styles.TEXT_BOLD);
        summary.setWrapText(true);
        for (int percent : new int[]{34, 23, 23, 20}) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(percent);
            table.getColumnConstraints().add(c);
        }
        table.setPadding(new Insets(4, 12, 4, 0));
        ScrollPane scroll = new ScrollPane(table);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox content = new VBox(12, new HBox(8, note, save), message, choices, summary, scroll);
        content.setPadding(new Insets(12, 20, 0, 20));

        copy.setOnAction(e -> copy());
        Button close = new Button("Close");
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8, copy, delete, spacer, close);
        footer.setPadding(new Insets(12, 16, 16, 16));

        BorderPane root = new BorderPane(content);
        root.setTop(header);
        root.setBottom(footer);
        fill(null);
        stage.setScene(new Scene(root, 760, 620));
        stage.setMinWidth(600);
        stage.setMinHeight(420);
        stage.show();
        root.requestFocus();
    }

    /**
     * Lists the saved tests, and picks the results so far, saved or not, against the newest one before them.
     *
     * @param keepBefore the test to keep on the left, or null
     */
    private void fill(SavedTest keepBefore) {
        List<TestHistory.Entry> entries;
        SavedTest now = SavedTest.of(report, "");
        try {
            entries = history.of(now);
        } catch (IOException e) {
            entries = List.of();
            say("Could not read the saved tests: " + e, Styles.DANGER);
        }
        TestHistory.Entry justSaved = history.justSaved(now);
        // Saving again is allowed: another controller of this model can have the same results
        note.setDisable(!now.hasResults());
        save.setDisable(!now.hasResults());
        List<Choice> choices = entries.stream().map(e -> new Choice(e.test(), e)).toList();
        filling = true;
        // Otherwise the box keeps the old position in the new list, and shows the wrong test
        before.getSelectionModel().clearSelection();
        after.getSelectionModel().clearSelection();
        before.getItems().setAll(choices);
        after.getItems().setAll(choices);
        if (justSaved == null && now.hasResults()) after.getItems().addFirst(new Choice(now, null));
        // Not always the newest by date: a clock can be wrong
        after.setValue(after.getItems().stream()
                .filter(c -> justSaved != null && c.entry() != null && c.entry().file().equals(justSaved.file())).findFirst()
                .orElse(after.getItems().isEmpty() ? null : after.getItems().getFirst()));
        before.setValue(choices.stream().filter(c -> c.test().equals(keepBefore)).findFirst()
                .orElse(choices.stream().filter(c -> !c.equals(after.getValue())).findFirst()
                        .orElse(choices.isEmpty() ? null : choices.getFirst())));
        filling = false;
        compare();
    }

    private void compare() {
        Choice a = before.getValue(), b = after.getValue();
        delete.setDisable(a == null);
        boolean same = a != null && a.equals(b);
        comparison = a == null || b == null || same ? null : Comparison.of(a.test(), b.test(), pad);
        copy.setDisable(comparison == null);
        table.getChildren().clear();
        summary.setText(comparison != null ? comparison.summary() + "."
                : a == null ? "No saved tests of this model yet. Save these results, then test again later to compare."
                : same && before.getItems().size() == 1 ? "This is the only saved test of this model, so there's nothing to compare it with yet."
                : same ? "That's the same test twice. Choose another, or test the controller again."
                : "Run some tests to compare them with the saved ones.");
        if (comparison == null) return;
        int row = 0;
        table.addRow(row++, heading("Test"), heading("Before"), heading("After"), heading("Change"));
        for (Comparison.Row r : comparison.rows()) {
            Label change = cell(r.change().text());
            change.getStyleClass().add(switch (r.change()) {
                case BETTER -> Styles.SUCCESS;
                case WORSE -> Styles.DANGER;
                default -> Styles.TEXT_MUTED;
            });
            table.addRow(row++, cell(r.test()), cell(r.before()), cell(r.after()), change);
        }
    }

    private static Node heading(String text) {
        Label l = cell(text);
        l.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        return l;
    }

    private static Label cell(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    private void save() {
        SavedTest keep = before.getValue() == null ? null : before.getValue().test();
        try {
            history.save(SavedTest.of(report, note.getText()));
        } catch (IOException e) {
            say("Could not save the results: " + e, Styles.DANGER);
            return;
        }
        say("Saved. Test the controller again later and come back here to see what changed.", Styles.SUCCESS);
        fill(keep);
        note.clear();
        note.setDisable(true);
        save.setDisable(true);
    }

    private void delete() {
        Choice c = before.getValue();
        if (c == null) return;
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "This can't be undone.");
        ask.initOwner(stage);
        ask.setTitle("Delete saved test");
        ask.setHeaderText("Delete the saved test \"" + c + "\"?");
        Button ok = (Button) ask.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText("Delete");
        // Enter shouldn't delete
        Button cancel = (Button) ask.getDialogPane().lookupButton(ButtonType.CANCEL);
        ok.setDefaultButton(false);
        cancel.setDefaultButton(true);
        ask.setOnShown(e -> Platform.runLater(cancel::requestFocus));
        if (ask.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            history.delete(c.entry());
            say("Deleted.", null);
        } catch (IOException e) {
            say("Could not delete it: " + e, Styles.DANGER);
        }
        fill(null);
    }

    private void copy() {
        ClipboardContent c = new ClipboardContent();
        c.putString(comparison.markdown());
        Clipboard.getSystemClipboard().setContent(c);
        say("Comparison copied as Markdown.", Styles.SUCCESS);
    }

    private void say(String text, String style) {
        message.setText(text);
        message.getStyleClass().removeAll(Styles.SUCCESS, Styles.DANGER, Styles.TEXT_MUTED);
        message.getStyleClass().add(style == null ? Styles.TEXT_MUTED : style);
    }
}
