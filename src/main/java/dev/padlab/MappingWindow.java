package dev.padlab;

import atlantafx.base.theme.Styles;
import javafx.animation.AnimationTimer;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The mapping wizard: asks for each gamepad control in turn, lighting it up on the drawing, then
 * shows what it found, with the drawing following the controller, before anything is saved.
 */
public final class MappingWindow {

    /** Size of the drawing while asking, and in the overview, which needs room for the list. */
    private static final double ASK_SCALE = 0.95, REVIEW_SCALE = 0.6;
    private static final double DEAD_ZONE = 0.05;

    private final GamepadService service;
    private final JoystickState device;
    private final String known;        // the mapping it had, or ""
    private final Map<MappingTarget, Binding> before;
    private final Runnable onSaved;
    private final MappingRecorder recorder;
    private final Stage stage = new Stage(StageStyle.EXTENDED);

    private final ControllerView view = new ControllerView();
    private final ProgressBar progress = new ProgressBar(0);
    private final Label step = new Label(), prompt = new Label(), detail = new Label(), message = new Label();
    private final Map<MappingTarget, Label> found = new EnumMap<>(MappingTarget.class);
    private final TextField text = new TextField();
    private final Label result = new Label();
    private final Button cancel = new Button("Cancel"), restart = new Button("Start over");
    private final Button back = new Button("Back"), skip = new Button("Skip"), finish = new Button("Skip the rest");
    private final Button save = new Button("Save and use");
    private final VBox overview;
    private MappingTarget drawn;       // the control lit up on the drawing
    private boolean gone, saving;
    private Boolean reviewing;         // which of the two pages is showing

    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            tick(now);
        }
    };

    /**
     * @param known   the mapping SDL has for the device, to start from, or ""
     * @param onSaved called on the JavaFX thread once the mapping is in use
     */
    public static void show(Window owner, GamepadService service, JoystickState device, String known, Runnable onSaved) {
        new MappingWindow(owner, service, device, known, onSaved);
    }

    private MappingWindow(Window owner, GamepadService service, JoystickState device, String known, Runnable onSaved) {
        this.service = service;
        this.device = device;
        this.onSaved = onSaved;
        this.known = known;
        before = MappingKey.parse(known);
        recorder = new MappingRecorder(device, before);

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Map " + device.name());
        stage.setResizable(false);
        stage.getIcons().setAll(AppInfo.icons());
        HeaderBar.setSystemColorScheme(stage, ColorScheme.DARK);

        Label title = new Label("Map " + device.name());
        title.getStyleClass().add(Styles.TEXT_BOLD);
        HeaderBar header = new HeaderBar();
        header.setCenter(title);
        header.setPadding(new Insets(4, 8, 4, 8));

        step.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        progress.setMaxWidth(Double.MAX_VALUE);
        progress.getStyleClass().add(Styles.SMALL);
        prompt.getStyleClass().add(Styles.TITLE_2);
        detail.getStyleClass().add(Styles.TEXT_MUTED);
        message.setMinHeight(24);
        Group drawing = new Group(view.node());

        overview = overview();
        VBox content = new VBox(8, step, progress, prompt, detail, new StackPane(drawing), message, overview);
        content.setPadding(new Insets(12, 24, 0, 24));
        content.setAlignment(Pos.TOP_CENTER);
        for (Node n : List.of(step, progress, message, overview)) n.managedProperty().bind(n.visibleProperty());

        cancel.setCancelButton(true);
        cancel.setOnAction(e -> stage.close());
        restart.setOnAction(e -> recorder.restart());
        back.setOnAction(e -> recorder.back());
        skip.setOnAction(e -> recorder.skip());
        finish.setOnAction(e -> recorder.finish());
        save.getStyleClass().add(Styles.ACCENT);
        save.setOnAction(e -> save());
        for (Button b : List.of(restart, back, skip, finish, save)) b.managedProperty().bind(b.visibleProperty());
        // Some arcade boards also type keys; a press must not activate a button here
        for (Button b : List.of(cancel, restart, back, skip, finish, save)) b.setFocusTraversable(false);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8, cancel, restart, spacer, back, skip, finish, save);
        footer.setPadding(new Insets(12, 16, 16, 16));

        BorderPane root = new BorderPane(content);
        root.setTop(header);
        root.setBottom(footer);
        stage.setScene(new Scene(root, 760, 740));
        stage.setOnHidden(e -> timer.stop());
        timer.start();
        stage.show();
        root.requestFocus();
    }

    /** What each control is mapped to, in three columns, and the mapping as text. */
    private VBox overview() {
        GridPane grid = new GridPane(6, 2);
        List<MappingTarget> targets = recorder.targets();
        int rows = (targets.size() + 2) / 3;
        for (int i = 0; i < targets.size(); i++) {
            MappingTarget t = targets.get(i);
            Label name = new Label(t.label());
            name.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            Label input = new Label();
            input.getStyleClass().add(Styles.TEXT_SMALL);
            found.put(t, input);
            Button change = new Button("Change");
            change.getStyleClass().addAll(Styles.SMALL, Styles.FLAT, Styles.ACCENT);
            change.setStyle("-fx-padding: 1 6;");
            change.setFocusTraversable(false);
            change.setOnAction(e -> recorder.redo(t));
            VBox both = new VBox(name, input);
            both.setMinWidth(150);
            grid.add(both, i / rows * 2, i % rows);
            grid.add(change, i / rows * 2 + 1, i % rows);
        }
        grid.setAlignment(Pos.CENTER);

        text.setEditable(false);
        text.setStyle("-fx-font-family: monospace; -fx-font-size: 11px;");
        text.setFocusTraversable(false);
        HBox.setHgrow(text, Priority.ALWAYS);
        Button copy = new Button("Copy");
        copy.setFocusTraversable(false);
        copy.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(text.getText());
            Clipboard.getSystemClipboard().setContent(c);
            showResult("Copied. Other SDL games and tools can use it too.", Styles.SUCCESS);
        });
        result.setWrapText(true);
        result.setMinHeight(Region.USE_PREF_SIZE);   // wrap instead of cutting off with "…"
        return new VBox(8, grid, new HBox(8, text, copy), result);
    }

    private void tick(long now) {
        JoystickState s = service.joysticks().stream().filter(j -> j.id() == device.id()).findFirst().orElse(null);
        if (s == null) {
            if (!gone) disconnected();
            return;
        }
        if (gone || saving) return;
        recorder.update(s, now);
        boolean done = recorder.phase() == MappingRecorder.Phase.DONE;
        if (reviewing == null || reviewing != done) showPage(done);
        if (done) {
            view.draw(preview(s, recorder.bindings()), DEAD_ZONE, 0, 0, null, null);
        } else {
            ask(recorder.current());
        }
    }

    private void showPage(boolean done) {
        reviewing = done;
        view.node().setScaleX(done ? REVIEW_SCALE : ASK_SCALE);
        view.node().setScaleY(done ? REVIEW_SCALE : ASK_SCALE);
        for (Node n : List.of(step, progress, message, back, skip, finish)) n.setVisible(!done);
        for (Node n : List.of(overview, restart, save)) n.setVisible(done);
        if (!done) return;
        drawn = null;
        Map<MappingTarget, Binding> b = recorder.bindings();
        found.forEach((t, label) -> label.setText(b.containsKey(t) ? b.get(t).text() : "—"));
        text.setText(device.key().line(device.name(), b, MappingKey.extras(known, b), false));
        boolean same = b.equals(before);
        save.setDisable(b.isEmpty() || same);
        showResult("", null);
        prompt.setText(b.isEmpty() ? "Nothing was mapped" : same ? "The mapping in use" : "Try it out");
        detail.setText(b.isEmpty() ? "Start over, or change one control at a time."
                : same ? "Change the controls that are wrong, or start over to map them all."
                : "The drawing follows your controller with the new mapping. Nothing is saved yet.");
    }

    private void ask(MappingTarget t) {
        if (drawn != t) {
            drawn = t;
            prompt.setText(t.prompt());
            detail.setText(t.detail());
            view.draw(example(t), 0, 0, 0, null, null);
        }
        boolean one = recorder.redoing();
        step.setText(one ? "Changing one control" : "Step " + (recorder.position() + 1) + " of " + recorder.targets().size());
        progress.setVisible(!one);
        progress.setProgress((double) recorder.position() / recorder.targets().size());
        back.setDisable(!one && recorder.position() == 0);
        skip.setText(one ? "Leave it unmapped" : "Skip");
        finish.setVisible(!one);
        switch (recorder.phase()) {
            case HELD -> show("Got it. Now let go.", Styles.SUCCESS);
            case SETTLING -> show("Let go of everything first.", null);
            default -> show(recorder.problem().isEmpty() ? "Then let go. Skip it if your controller doesn't have one."
                    : recorder.problem(), recorder.problem().isEmpty() ? null : Styles.WARNING);
        }
    }

    private void show(String s, String style) {
        message.setText(s);
        style(message, style);
    }

    private void showResult(String s, String style) {
        result.setText(s);
        style(result, style);
    }

    private static void style(Label label, String style) {
        label.getStyleClass().removeAll(Styles.SUCCESS, Styles.WARNING, Styles.DANGER);
        if (style != null) label.getStyleClass().add(style);
    }

    private void disconnected() {
        gone = true;
        showPage(false);
        for (Node n : List.of(step, progress, back, skip, finish)) n.setVisible(false);
        prompt.setText("The controller was disconnected");
        detail.setText("Connect it again and start over. Nothing was saved.");
        show("", null);
        view.node().setVisible(false);
        cancel.setText("Close");
    }

    private void save() {
        saving = true;
        save.setDisable(true);
        service.saveMapping(device.id(), recorder.bindings(), MappingKey.extras(known, recorder.bindings()), error -> Platform.runLater(() -> {
            saving = false;
            if (error == null) {
                stage.close();
                onSaved.run();
            } else {
                save.setDisable(false);
                showResult(error, Styles.DANGER);
            }
        }));
    }

    // ------------------------------------------------------------------ drawing

    /** A controller with just this control used. */
    private static GamepadState example(MappingTarget t) {
        short[] axes = new short[GamepadState.AXIS_COUNT];
        boolean[] buttons = new boolean[GamepadState.BUTTON_COUNT];
        if (t.kind() == MappingTarget.Kind.BUTTON) buttons[t.index()] = true;
        else axes[t.index()] = Short.MAX_VALUE;
        return state(axes, buttons);
    }

    /** What the mapping makes of the device's inputs, as SDL will. */
    static GamepadState preview(JoystickState s, Map<MappingTarget, Binding> bindings) {
        short[] axes = new short[GamepadState.AXIS_COUNT];
        boolean[] buttons = new boolean[GamepadState.BUTTON_COUNT];
        bindings.forEach((t, b) -> {
            switch (t.kind()) {
                case BUTTON -> buttons[t.index()] = b.pressed(s) >= 0.5;
                case TRIGGER -> axes[t.index()] = (short) Math.round(b.pressed(s) * Short.MAX_VALUE);
                case STICK -> axes[t.index()] = (short) Math.round(b.value(s) * Short.MAX_VALUE);
            }
        });
        return state(axes, buttons);
    }

    private static GamepadState state(short[] axes, boolean[] buttons) {
        boolean[] present = new boolean[GamepadState.BUTTON_COUNT];
        Arrays.fill(present, true);
        return new GamepadState(0, "", "", 0, 0, axes, buttons, present, true, 0, -1, null, 0, new GamepadState.Finger[0]);
    }
}
