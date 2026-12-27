package dev.padlab;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.Styles;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.application.ColorScheme;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static dev.padlab.ButtonTest.LT;
import static dev.padlab.ButtonTest.RT;
import static dev.padlab.GamepadState.*;

public final class PadLabApp extends Application {

    private static final String MONO = "-fx-font-family: monospace;";
    private static final long DRIFT_TEST_NANOS = 3_000_000_000L;
    private static final long RATE_TEST_NANOS = 4_000_000_000L;
    private static final String CONNECT = "Connect a controller";
    private static final String CONNECT_DETAIL = "USB or Bluetooth — it shows up here as soon as SDL sees it";
    private static final String DRIFT_HINT = "Flick both sticks, let go of them, then start the test.";
    private static final String TRIGGER_HINT = "Finds jumps, stops and triggers that don't return to 0.";
    private static final String RATE_HINT = "Keep both sticks moving in circles while it measures.";

    private static final String CHIP = "-fx-padding: 2 8; -fx-background-radius: 4; -fx-border-radius: 4; -fx-border-width: 1;";
    private static final String CHIP_IDLE = CHIP + "-fx-border-color: #484f58; -fx-text-fill: #7d8590;";
    private static final String CHIP_TESTED = CHIP + "-fx-border-color: #3fb950; -fx-text-fill: #3fb950;";
    private static final String CHIP_CHATTER = CHIP + "-fx-border-color: #d29922; -fx-text-fill: #d29922;";
    private static final String CHIP_PRESSED = CHIP + "-fx-border-color: #2f81f7; -fx-background-color: #2f81f7; -fx-text-fill: white;";

    private record Chip(Label label, int button) {
    }

    private record LogRow(String text, boolean chatter) {
    }

    /** @param gamepad false for a device SDL has no gamepad mapping for: only its raw inputs can be shown */
    private record PadItem(int id, String name, boolean gamepad) {
        @Override
        public String toString() {
            return name + "  (#" + id + ")";
        }
    }

    private GamepadService service;
    private String startupError;

    private final ControllerView view = new ControllerView();
    private final GraphView graphView = new GraphView();
    private final Map<Integer, AxisHistory> histories = new HashMap<>();   // per controller id
    private final ToggleButton controllerButton = new ToggleButton("Controller");
    private final ToggleButton graphButton = new ToggleButton("Graph");
    private final RawView rawView = new RawView();
    private final ToggleButton rawButton = new ToggleButton("Raw");
    private final BooleanProperty rawOnly = new SimpleBooleanProperty();   // the selected device isn't a gamepad
    private final BooleanProperty mapped = new SimpleBooleanProperty();    // PadLab has its own mapping for it
    private Toggle viewBeforeRaw;      // what to go back to when a gamepad is selected again
    private final Label rawFacts = new Label();
    private boolean syncingPicker, pickedByUser;
    private final ComboBox<Integer> graphSeconds = new ComboBox<>();
    private final ToggleButton zoomButton = new ToggleButton("Zoom ×10");
    private final ToggleButton pauseButton = new ToggleButton("Pause");
    private AxisHistory pausedHistory;   // a frozen copy while the graph is paused
    private long pausedAt;
    private final MotionView motionView = new MotionView();
    private final Label motionReadout = mono();
    private final Label motionInfo = new Label();
    private final Button resetOrientation = new Button("Reset orientation");
    private final Label touchReadout = mono();

    private final TabPane tabs = new TabPane();
    private boolean leavingTab;        // the tab is changing because of the controller, not the user
    private Tab wantedTab;             // the one last chosen, which this controller may not have
    private Tab sticksTab, buttonsTab, motionTab, touchpadTab, rumbleTab;
    private final ComboBox<PadItem> picker = new ComboBox<>();
    private final Label info = new Label();
    private final Label status = new Label();
    private final PauseTransition statusReset = new PauseTransition(Duration.seconds(6));
    private String sdlStatus = "";

    private final Slider deadzone = new Slider(0, Settings.MAX_DEAD_ZONE, Settings.DEFAULTS.deadZone());
    private final Label deadzoneValue = new Label();
    private final Label leftReadout = mono();
    private final Label rightReadout = mono();
    private final Label triggerReadout = mono();
    private final Label driftResult = new Label(DRIFT_HINT);
    private final Label deadzoneHint = new Label();
    private final Button copyDeadzones = new Button("Copy dead zones");
    private final Label rumbleResult = new Label();
    private final Button circularityButton = new Button();
    private final Label circularityResult = new Label("Rotate each stick around its edge to trace its outer range.");
    private final Button triggerButton = new Button();
    private final Label triggerResult = new Label(TRIGGER_HINT);
    private final Button rateButton = new Button("Measure polling rate (4 s)");
    private final Label rateResult = new Label(RATE_HINT);
    private final Slider lowMotor = new Slider(0, 1, Settings.DEFAULTS.lowMotor());
    private final Slider highMotor = new Slider(0, 1, Settings.DEFAULTS.highMotor());

    private final Map<Integer, ButtonTest> buttonTests = new HashMap<>();   // per controller id
    private final FlowPane checklist = new FlowPane(6, 6);
    private final List<Chip> chips = new ArrayList<>();
    private String checklistKey;       // which controller and layout the chips were built for
    private final Label checklistSummary = new Label();
    private final Label logSummary = new Label();
    private final ListView<LogRow> log = new ListView<>();
    private boolean logDirty = true;

    private double peakL, peakR;
    private final TestHistory history = TestHistory.inSettings();
    private long driftEnds;          // 0 when no test is running
    private double driftMaxL, driftMaxR;
    private DriftResult drift;       // of the selected controller, null if not tested
    private PollingRate rate;        // the same
    private final CircularityTest circleL = new CircularityTest();
    private final CircularityTest circleR = new CircularityTest();
    private boolean circularityRunning;
    private final TriggerTest triggerL = new TriggerTest(), triggerR = new TriggerTest();
    private TriggerResult travelL, travelR;     // null until a test has a result
    private long triggerTestFrom;               // SDL time the running trigger test started at, 0 if it isn't running
    private boolean rateRunning;
    private Integer lastSelectedId;

    private Stage window;
    private final CheckMenuItem onTop = new CheckMenuItem("Always on top");
    private Settings settings = Settings.DEFAULTS;      // as last loaded or saved
    /** Saves a moment after the last change, so dragging a slider doesn't write the file over and over. */
    private final PauseTransition settingsSave = new PauseTransition(Duration.seconds(1));

    @Override
    public void init() {
        try {
            service = GamepadService.start();
        } catch (IllegalStateException e) {
            startupError = e.getMessage();
        }
    }

    @Override
    public void start(Stage stage) {
        window = stage;
        Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());

        // Integrated title bar: the app draws the header, the OS keeps its window buttons.
        stage.initStyle(StageStyle.EXTENDED);
        HeaderBar.setSystemColorScheme(stage, ColorScheme.DARK);

        BorderPane root = new BorderPane();
        root.setTop(header(stage));
        root.setCenter(centre());
        root.setRight(sidePanel());
        HBox statusBar = new HBox(status);
        statusBar.setPadding(new Insets(6, 12, 6, 12));
        status.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        root.setBottom(statusBar);

        if (service == null) {
            status.setText(startupError.lines().findFirst().orElse("SDL3 failed to start"));
            view.drawMessage("SDL3 could not be loaded",
                    "Linux: sudo apt install libsdl3-0 · macOS: brew install sdl3 · Windows: put SDL3.dll next to the app");
            System.err.println(startupError);
        } else {
            sdlStatus = (service.sdlLocation().equals(dev.padlab.sdl.Sdl3.BUILT_IN)
                    ? "SDL " + service.sdlVersion() + ", built into the app"
                    : "SDL " + service.sdlVersion() + ", loaded from " + service.sdlLocation());
            status.setText(sdlStatus);
            new AnimationTimer() {
                @Override
                public void handle(long now) {
                    tick(now);
                }
            }.start();
        }

        stage.setTitle("PadLab — controller tester");
        stage.getIcons().setAll(AppInfo.icons());
        stage.setScene(new Scene(root, Settings.DEFAULTS.width(), Settings.DEFAULTS.height()));
        stage.setMinWidth(Settings.MIN_WIDTH);
        stage.setMinHeight(Settings.MIN_HEIGHT);
        loadSettings();
        stage.show();
    }

    @Override
    public void stop() {
        saveSettings();
        if (service != null) service.close();
    }

    // ------------------------------------------------------------------ settings

    /** Applies the saved settings and starts watching for changes. Call it before showing the window. */
    private void loadSettings() {
        try {
            settings = Settings.load(Settings.file());
        } catch (IOException e) {
            System.err.println("Could not read the settings: " + e);
        }
        Settings s = settings;
        if (s.width() != Settings.DEFAULTS.width() || s.height() != Settings.DEFAULTS.height()) {
            // The screen may be smaller than the one it was on last time
            Rectangle2D screen = Screen.getPrimary().getVisualBounds();
            window.setWidth(Math.min(s.width(), Math.max(Settings.MIN_WIDTH, screen.getWidth())));
            window.setHeight(Math.min(s.height(), Math.max(Settings.MIN_HEIGHT, screen.getHeight())));
        }
        window.setMaximized(s.maximized());
        onTop.setSelected(s.alwaysOnTop());
        deadzone.setValue(s.deadZone());
        graphSeconds.setValue(s.graphSeconds());
        zoomButton.setSelected(s.graphZoom());
        lowMotor.setValue(s.lowMotor());
        highMotor.setValue(s.highMotor());
        (switch (s.view()) {
            case CONTROLLER -> controllerButton;
            case GRAPH -> graphButton;
            case RAW -> rawButton;
        }).setSelected(true);
        wantedTab = tabs.getTabs().get(s.tab().ordinal());      // selected once a controller has it

        settingsSave.setOnFinished(e -> saveSettings());
        for (ObservableValue<?> v : List.of(window.widthProperty(), window.heightProperty(), window.maximizedProperty(),
                onTop.selectedProperty(), deadzone.valueProperty(), graphSeconds.valueProperty(),
                zoomButton.selectedProperty(), lowMotor.valueProperty(), highMotor.valueProperty(),
                controllerButton.selectedProperty(), graphButton.selectedProperty(), rawButton.selectedProperty(),
                tabs.getSelectionModel().selectedItemProperty())) {
            v.addListener((obs, was, now) -> settingsSave.playFromStart());
        }
    }

    private Settings currentSettings() {
        // The size to go back to, not that of the whole screen
        boolean normal = !window.isMaximized() && !window.isFullScreen() && !window.isIconified();
        // Devices that aren't gamepads always show the raw view; that wasn't chosen
        Toggle shown = rawOnly.get() ? viewBeforeRaw : controllerButton.getToggleGroup().getSelectedToggle();
        return new Settings(normal ? window.getWidth() : settings.width(), normal ? window.getHeight() : settings.height(),
                window.isMaximized(), onTop.isSelected(),
                shown == graphButton ? Settings.View.GRAPH : shown == rawButton ? Settings.View.RAW : Settings.View.CONTROLLER,
                Settings.SideTab.values()[tabs.getTabs().indexOf(wantedTab)],
                deadzone.getValue(), graphSeconds.getValue(), zoomButton.isSelected(),
                lowMotor.getValue(), highMotor.getValue());
    }

    private void saveSettings() {
        if (window == null) return;
        settingsSave.stop();
        Settings now = currentSettings();
        if (now.equals(settings)) return;
        try {
            now.save(Settings.file());
            settings = now;
        } catch (IOException e) {
            System.err.println("Could not save the settings: " + e);
        }
    }

    // ------------------------------------------------------------------ layout

    /** Title bar with the app name and menus on the left, the controller picker in the middle. */
    private Node header(Stage stage) {
        Label title = new Label(AppInfo.NAME);
        title.getStyleClass().add(Styles.TITLE_4);
        HeaderBar.setDragType(title, HeaderDragType.DRAGGABLE);

        MenuBar menus = menuBar(stage);
        HBox left = new HBox(10, title, menus);
        left.setAlignment(Pos.CENTER_LEFT);
        HeaderBar.setDragType(left, HeaderDragType.TRANSPARENT);

        picker.setPromptText("No controller connected");
        picker.setPrefWidth(320);
        picker.valueProperty().addListener((obs, was, now) -> {
            if (!syncingPicker) pickedByUser = true;
        });
        info.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        HBox.setMargin(info, new Insets(0, 12, 0, 0));
        HeaderBar.setDragType(info, HeaderDragType.DRAGGABLE);
        HBox center = new HBox(12, picker, info);
        center.setAlignment(Pos.CENTER);
        HeaderBar.setDragType(center, HeaderDragType.TRANSPARENT);

        HeaderBar bar = new HeaderBar();
        bar.setLeft(left);
        bar.setCenter(center);
        bar.setPadding(new Insets(6, 12, 6, 14));
        return new VBox(bar, new Separator());
    }

    private MenuBar menuBar(Stage stage) {
        MenuItem quit = item("Quit", new KeyCodeCombination(KeyCode.Q, KeyCombination.SHORTCUT_DOWN), Platform::exit);
        MenuItem save = item("Save test report…", new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN),
                () -> saveReport(stage));
        MenuItem copy = item("Copy test report", new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN,
                KeyCombination.SHIFT_DOWN), this::copyReport);
        MenuItem compare = item("Save or compare results…", new KeyCodeCombination(KeyCode.H, KeyCombination.SHORTCUT_DOWN),
                () -> compare(stage));
        save.disableProperty().bind(picker.valueProperty().isNull().or(rawOnly));
        compare.disableProperty().bind(picker.valueProperty().isNull().or(rawOnly));
        copy.disableProperty().bind(picker.valueProperty().isNull().or(rawOnly));
        Menu file = new Menu("File", null, save, copy, new SeparatorMenuItem(), compare, new SeparatorMenuItem(), quit);

        Menu controller = new Menu("Controller", null,
                item("Rumble 1 s", new KeyCodeCombination(KeyCode.R, KeyCombination.SHORTCUT_DOWN), this::rumble),
                item("Trigger motors 1 s", null, this::rumbleTriggers),
                new SeparatorMenuItem(),
                item("Test for stick drift", new KeyCodeCombination(KeyCode.D, KeyCombination.SHORTCUT_DOWN),
                        this::startDriftTest),
                item("Test stick circularity", new KeyCodeCombination(KeyCode.T, KeyCombination.SHORTCUT_DOWN),
                        this::toggleCircularityTest),
                item("Test triggers", new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN),
                        this::toggleTriggerTest),
                item("Measure polling rate", new KeyCodeCombination(KeyCode.P, KeyCombination.SHORTCUT_DOWN),
                        this::measurePollingRate),
                item("Restart button test", new KeyCodeCombination(KeyCode.B, KeyCombination.SHORTCUT_DOWN),
                        this::restartButtonTest),
                item("Reset trigger peaks", null, this::resetPeaks),
                item("Reset orientation", null, this::resetOrientation),
                new SeparatorMenuItem(),
                item("Reset raw ranges", null, this::resetRaw));
        // Everything but the last item is for gamepads
        for (MenuItem i : controller.getItems()) {
            if (i != controller.getItems().getLast()) i.disableProperty().bind(rawOnly);
        }
        MenuItem map = item("Map buttons and sticks…", new KeyCodeCombination(KeyCode.M, KeyCombination.SHORTCUT_DOWN),
                () -> map(stage));
        MenuItem copyMapping = item("Copy mapping", null, this::copyMapping);
        MenuItem forget = item("Forget my mapping…", null, () -> forgetMapping(stage));
        map.disableProperty().bind(picker.valueProperty().isNull());
        copyMapping.disableProperty().bind(picker.valueProperty().isNull().or(rawOnly));
        forget.disableProperty().bind(mapped.not());
        controller.getItems().addAll(new SeparatorMenuItem(), map, copyMapping, forget);

        CheckMenuItem graph = new CheckMenuItem("Graph");
        graph.setAccelerator(new KeyCodeCombination(KeyCode.G, KeyCombination.SHORTCUT_DOWN));
        graph.selectedProperty().bindBidirectional(graphButton.selectedProperty());
        graph.disableProperty().bind(rawOnly);
        CheckMenuItem raw = new CheckMenuItem("Raw inputs");
        raw.setAccelerator(new KeyCodeCombination(KeyCode.I, KeyCombination.SHORTCUT_DOWN));
        raw.selectedProperty().bindBidirectional(rawButton.selectedProperty());
        raw.disableProperty().bind(rawOnly);
        onTop.selectedProperty().addListener((obs, was, now) -> stage.setAlwaysOnTop(now));
        MenuItem fullScreen = item("Full screen", new KeyCodeCombination(KeyCode.F11),
                () -> stage.setFullScreen(!stage.isFullScreen()));
        Menu view = new Menu("View", null,
                item("Sticks", new KeyCodeCombination(KeyCode.DIGIT1, KeyCombination.SHORTCUT_DOWN), () -> show(sticksTab)),
                item("Buttons", new KeyCodeCombination(KeyCode.DIGIT2, KeyCombination.SHORTCUT_DOWN), () -> show(buttonsTab)),
                item("Motion", new KeyCodeCombination(KeyCode.DIGIT3, KeyCombination.SHORTCUT_DOWN), () -> show(motionTab)),
                item("Touchpad", new KeyCodeCombination(KeyCode.DIGIT4, KeyCombination.SHORTCUT_DOWN), () -> show(touchpadTab)),
                item("Rumble", new KeyCodeCombination(KeyCode.DIGIT5, KeyCombination.SHORTCUT_DOWN), () -> show(rumbleTab)),
                new SeparatorMenuItem(),
                graph, raw,
                new SeparatorMenuItem(),
                onTop, fullScreen);

        Menu help = new Menu("Help", null,
                item("About " + AppInfo.NAME, new KeyCodeCombination(KeyCode.F1),
                        () -> AboutWindow.show(stage, service, getHostServices())));

        MenuBar bar = new MenuBar(file, controller, view, help);
        bar.setUseSystemMenuBar(true);   // macOS: menus go to the top of the screen
        bar.setStyle("-fx-background-color: transparent; -fx-border-width: 0; -fx-padding: 0;");
        return bar;
    }

    private static MenuItem item(String text, KeyCombination accelerator, Runnable action) {
        MenuItem item = new MenuItem(text);
        if (accelerator != null) item.setAccelerator(accelerator);
        item.setOnAction(e -> action.run());
        return item;
    }

    /** The controller drawing, the graph or the raw inputs, with a switch between them and their controls. */
    private Node centre() {
        ToggleGroup views = new ToggleGroup();
        controllerButton.setToggleGroup(views);
        graphButton.setToggleGroup(views);
        rawButton.setToggleGroup(views);
        controllerButton.getStyleClass().add(Styles.LEFT_PILL);
        graphButton.getStyleClass().add(Styles.CENTER_PILL);
        rawButton.getStyleClass().add(Styles.RIGHT_PILL);
        controllerButton.disableProperty().bind(rawOnly);
        graphButton.disableProperty().bind(rawOnly);
        controllerButton.setSelected(true);
        // One of them is always selected; turning the graph or raw inputs off shows the controller
        views.selectedToggleProperty().addListener((obs, was, now) -> {
            if (now == null) (rawOnly.get() ? rawButton : controllerButton).setSelected(true);
        });
        view.node().visibleProperty().bind(controllerButton.selectedProperty());
        graphView.node().visibleProperty().bind(graphButton.selectedProperty());
        rawView.node().visibleProperty().bind(rawButton.selectedProperty());
        rawOnly.addListener((obs, was, now) -> {
            if (now) {
                viewBeforeRaw = views.getSelectedToggle();
                rawButton.setSelected(true);
            } else {
                viewBeforeRaw.setSelected(true);
            }
        });

        graphSeconds.getItems().setAll(Settings.GRAPH_SECONDS);
        graphSeconds.setValue(Settings.DEFAULTS.graphSeconds());
        graphSeconds.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer s) {
                return s == null ? "" : s + " s";
            }

            @Override
            public Integer fromString(String text) {
                return Integer.valueOf(text.replace(" s", "").trim());
            }
        });
        graphSeconds.getStyleClass().add(Styles.SMALL);
        zoomButton.getStyleClass().add(Styles.SMALL);
        pauseButton.getStyleClass().add(Styles.SMALL);
        pauseButton.selectedProperty().addListener((obs, was, now) -> {
            if (!now) {
                pausedHistory = null;
                return;
            }
            PadItem sel = picker.getValue();
            AxisHistory h = sel == null ? null : histories.get(sel.id());
            if (h == null) {
                pauseButton.setSelected(false);
            } else {
                pausedHistory = h.copy();
                pausedAt = service.sdlNanos();
            }
        });
        Label window = new Label("Window");
        window.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        HBox graphControls = new HBox(8, window, graphSeconds, zoomButton, pauseButton);
        graphControls.setAlignment(Pos.CENTER_RIGHT);
        graphControls.visibleProperty().bind(graphButton.selectedProperty());

        Button resetRaw = new Button("Reset ranges");
        resetRaw.getStyleClass().add(Styles.SMALL);
        resetRaw.setOnAction(e -> resetRaw());
        HBox rawControls = new HBox(8, resetRaw);
        rawControls.setAlignment(Pos.CENTER_RIGHT);
        rawControls.visibleProperty().bind(rawButton.selectedProperty().and(picker.valueProperty().isNotNull()));

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(0, controllerButton, graphButton, rawButton, spacer,
                new StackPane(graphControls, rawControls));
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMaxWidth(ControllerView.W);

        StackPane canvases = new StackPane(view.node(), graphView.node(), rawView.node());
        // SDL_joystick.c drops changes within 1/80 of the range of an axis's first value until it
        // moves further once, to hide jitter on connection; at-rest noise is invisible until then.
        Label graphNote = new Label("SDL ignores changes under 1.25% on each axis until it first moves further, "
                + "so move each stick once before looking for noise at rest.");
        graphNote.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        graphNote.setWrapText(true);
        graphNote.setMaxWidth(ControllerView.W);
        graphNote.visibleProperty().bind(graphButton.selectedProperty());
        Label rawNote = new Label("What the device sends, before SDL maps it to a gamepad. Inputs are numbered from 0, "
                + "as SDL does. Changes under 1.25% are ignored on each axis until it first moves further.");
        rawNote.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        rawNote.setWrapText(true);
        rawNote.setMaxWidth(ControllerView.W);
        rawNote.visibleProperty().bind(rawButton.selectedProperty());
        StackPane notes = new StackPane(graphNote, rawNote);
        notes.setAlignment(Pos.TOP_CENTER);
        VBox centre = new VBox(10, bar, canvases, notes);
        centre.setAlignment(Pos.TOP_CENTER);
        centre.setPadding(new Insets(12, 16, 16, 16));
        return centre;
    }

    private Node sidePanel() {
        // Sticks
        deadzone.setMajorTickUnit(0.05);
        deadzoneValue.textProperty().bind(deadzone.valueProperty().map(v -> Math.round(v.doubleValue() * 100) + "%"));
        HBox dzRow = new HBox(8, new Label("Dead zone"), deadzone, deadzoneValue);
        dzRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(deadzone, Priority.ALWAYS);

        Button driftButton = new Button("Test for stick drift (3 s)");
        driftButton.setOnAction(e -> startDriftTest());
        driftResult.setWrapText(true);
        deadzoneHint.setWrapText(true);
        copyDeadzones.getStyleClass().add(Styles.SMALL);
        copyDeadzones.setOnAction(e -> copyDeadzones());
        for (Node n : List.of(deadzoneHint, copyDeadzones)) n.managedProperty().bind(n.visibleProperty());
        showSuggestedDeadzones();

        circularityButton.setOnAction(e -> toggleCircularityTest());
        circularityResult.setWrapText(true);
        updateCircularityButton();

        // Motion
        motionInfo.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        motionInfo.setWrapText(true);
        resetOrientation.setOnAction(e -> resetOrientation());

        // Polling rate
        rateButton.setOnAction(e -> measurePollingRate());
        rateResult.setWrapText(true);

        // Triggers
        Button resetPeaks = new Button("Reset peaks");
        resetPeaks.getStyleClass().add(Styles.SMALL);
        resetPeaks.setOnAction(e -> resetPeaks());

        triggerButton.setOnAction(e -> toggleTriggerTest());
        triggerResult.setWrapText(true);
        updateTriggerButton();

        // Buttons
        Button restart = new Button("Start over");
        restart.getStyleClass().add(Styles.SMALL);
        restart.setOnAction(e -> restartButtonTest());
        HBox checklistRow = new HBox(8, checklistSummary, new javafx.scene.layout.Region(), restart);
        HBox.setHgrow(checklistRow.getChildren().get(1), Priority.ALWAYS);
        checklistRow.setAlignment(Pos.CENTER_LEFT);
        Label checklistHint = new Label("Press every button and trigger once. Each turns green when it works, "
                + "or orange if it chatters.");
        Label chatterHint = new Label(String.format("Chatter is a press less than %d ms after the same button "
                + "was released: too fast for a finger, so usually a worn switch.", ButtonTest.CHATTER_NANOS / 1_000_000));
        for (Label l : List.of(checklistHint, chatterHint, logSummary)) l.setWrapText(true);
        for (Label l : List.of(checklistHint, chatterHint)) l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        log.setPrefHeight(240);
        log.setMinHeight(160);
        log.setFocusTraversable(false);
        log.getStyleClass().add(Styles.DENSE);
        log.setPlaceholder(new Label("Press any button."));
        log.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(LogRow row, boolean empty) {
                super.updateItem(row, empty);
                setText(empty || row == null ? null : row.text());
                setStyle(MONO + (row != null && row.chatter() ? "-fx-text-fill: -color-warning-fg;" : ""));
            }
        });

        // Rumble
        Button rumble = new Button("Rumble 1 s");
        rumble.getStyleClass().add(Styles.ACCENT);
        rumble.setOnAction(e -> rumble());
        Button triggers = new Button("Trigger motors 1 s");
        triggers.setOnAction(e -> rumbleTriggers());
        rumbleResult.setWrapText(true);

        sticksTab = tab("Sticks",
                dzRow, leftReadout, rightReadout,
                new Separator(), subheading("Drift"), driftButton, driftResult, deadzoneHint, copyDeadzones,
                new Separator(), subheading("Circularity"), circularityButton, circularityResult,
                new Separator(), subheading("Polling rate"), rateButton, rateResult);
        buttonsTab = tab("Buttons",
                subheading("Checklist"), checklistRow, checklist, checklistHint,
                new Separator(), subheading("Triggers"), triggerReadout, resetPeaks, triggerButton, triggerResult,
                new Separator(), subheading("Log"), logSummary, log, chatterHint);
        motionTab = tab("Motion", motionView.node(), motionReadout, motionInfo, resetOrientation);
        touchpadTab = tab("Touchpad", touchReadout);
        rumbleTab = tab("Rumble",
                labelled("Low-frequency motor", lowMotor), labelled("High-frequency motor", highMotor),
                new HBox(8, rumble, triggers), rumbleResult);

        // In the order of Settings.SideTab
        tabs.getTabs().setAll(sticksTab, buttonsTab, motionTab, touchpadTab, rumbleTab);
        wantedTab = sticksTab;
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, was, now) -> {
            if (!leavingTab) wantedTab = now;
        });
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);   // compact headers, so all five tabs fit side by side
        tabs.setPrefWidth(380);

        // Shown instead of the tabs for a device that isn't a gamepad
        Label why = new Label("SDL has no gamepad mapping for this device, so PadLab can't tell which input is a "
                + "stick, a trigger or a named button. It shows them all by number instead; the tests in the "
                + "tabs need a gamepad.");
        Label how = new Label("Move each axis from end to end and press every button. The range each axis covered "
                + "and the buttons that worked turn green. \"Reset ranges\" starts over.");
        rawFacts.setWrapText(true);
        for (Label l : List.of(why, how)) l.setWrapText(true);
        Label mapHint = new Label("If it does have a gamepad's buttons and sticks, show PadLab which is which. "
                + "Then every test works with it.");
        mapHint.setWrapText(true);
        Button map = new Button("Map as a gamepad…");
        map.setOnAction(e -> map(map.getScene().getWindow()));
        VBox raw = new VBox(10, subheading("Device"), rawFacts, new Separator(), subheading("Not a gamepad"), why,
                mapHint, map, new Separator(), subheading("How to test it"), how);
        raw.setPadding(new Insets(16));
        raw.setPrefWidth(380);      // like the tabs; its unwrapped text would ask for far more
        raw.visibleProperty().bind(rawOnly);
        tabs.visibleProperty().bind(rawOnly.not());
        return new StackPane(tabs, raw);
    }

    /** A tab whose content scrolls if it's taller than the window. */
    private static Tab tab(String title, Node... content) {
        VBox box = new VBox(10, content);
        box.setPadding(new Insets(16));
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return new Tab(title, scroll);
    }

    /** Switches to a tab, unless the selected controller doesn't have what it shows. */
    private void show(Tab tab) {
        if (tab.isDisable()) return;
        wantedTab = tab;
        tabs.getSelectionModel().select(tab);
    }

    /**
     * Greys out Motion and Touchpad for controllers without them. If one was open, shows another
     * tab until there's a controller that has it.
     */
    private void updateTabs(GamepadState s) {
        motionTab.setDisable(s == null || s.motion() == null);
        touchpadTab.setDisable(s == null || s.touchpads() == 0);
        Tab tab = wantedTab.isDisable() ? sticksTab : wantedTab;
        if (tabs.getSelectionModel().getSelectedItem() != tab) {
            leavingTab = true;
            tabs.getSelectionModel().select(tab);
            leavingTab = false;
        }
    }

    // ------------------------------------------------------------------ actions (buttons and menus)

    /** Everything measured so far for the selected controller, or null if there is none. */
    private TestReport report() {
        PadItem sel = picker.getValue();
        if (service == null || sel == null) return null;
        GamepadState s = service.snapshot().stream().filter(p -> p.id() == sel.id()).findFirst().orElse(null);
        ButtonTest buttons = buttonTests.get(sel.id());
        if (s == null || buttons == null) return null;
        return new TestReport(s, LocalDateTime.now(), AppInfo.version(), service.sdlVersion(),
                AppInfo.details(service).get("OS"), drift, circleL, circleR, rate, buttons, peakL, peakR,
                travelL, travelR);
    }

    private void saveReport(Stage stage) {
        TestReport report = report();
        if (report == null) return;
        String text = report.markdown();      // before the dialog: testing goes on behind it
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save test report");
        chooser.setInitialFileName(report.fileName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Markdown", "*.md"));
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        try {
            Files.writeString(file.toPath(), text);
            showStatus("Report saved to " + file, Styles.SUCCESS);
        } catch (IOException e) {
            showStatus("Could not save the report: " + e, Styles.DANGER);
        }
    }

    private void copyReport() {
        TestReport report = report();
        if (report == null) return;
        ClipboardContent c = new ClipboardContent();
        c.putString(report.markdown());
        Clipboard.getSystemClipboard().setContent(c);
        showStatus("Report copied", Styles.SUCCESS);
    }

    private void compare(Stage stage) {
        TestReport report = report();
        if (report != null) CompareWindow.show(stage, history, report);
    }

    /** Shows a message in the status bar for a few seconds, then the SDL version again. */
    private void showStatus(String text, String style) {
        status.setText(text);
        status.getStyleClass().remove(Styles.TEXT_MUTED);     // it would hide the result's colour
        setResultStyle(status, style);
        statusReset.setOnFinished(e -> {
            status.setText(sdlStatus);
            setResultStyle(status, null);
            if (!status.getStyleClass().contains(Styles.TEXT_MUTED)) status.getStyleClass().add(Styles.TEXT_MUTED);
        });
        statusReset.playFromStart();
    }

    private void startDriftTest() {
        if (service == null) return;
        show(sticksTab);
        drift = null;
        showSuggestedDeadzones();
        driftMaxL = driftMaxR = 0;
        driftEnds = System.nanoTime() + DRIFT_TEST_NANOS;
        driftResult.setText("Testing… don't touch the sticks.");
        driftResult.getStyleClass().removeAll(Styles.SUCCESS, Styles.WARNING, Styles.DANGER);
    }

    private void toggleCircularityTest() {
        if (service == null) return;
        show(sticksTab);
        if (circularityRunning) {
            circularityRunning = false;
            showCircularity();
        } else {
            circleL.clear();
            circleR.clear();
            circularityRunning = true;
            setResultStyle(circularityResult, null);
        }
        updateCircularityButton();
    }

    private void updateCircularityButton() {
        circularityButton.setText(circularityRunning ? "Finish circularity test" : "Test stick circularity");
        circularityButton.getStyleClass().remove(Styles.ACCENT);
        if (circularityRunning) circularityButton.getStyleClass().add(Styles.ACCENT);
    }

    /** Live progress while the test runs, the verdict once it is finished. */
    private void showCircularity() {
        if (circularityRunning) {
            circularityResult.setText(String.format(
                    "Rotate both sticks slowly around their edges, a few times each.%n"
                            + "Directions covered: left %.0f%%, right %.0f%%",
                    circleL.coverage() * 100, circleR.coverage() * 100));
            return;
        }
        String left = circularityLine("Left", circleL);
        String right = circularityLine("Right", circleR);
        if (left == null && right == null) {
            circularityResult.setText("No stick reached its edge. Push each stick all the way out and rotate it.");
            setResultStyle(circularityResult, Styles.WARNING);
            return;
        }
        StringBuilder text = new StringBuilder();
        if (left != null) text.append(left);
        if (right != null) text.append(text.isEmpty() ? "" : "\n").append(right);
        boolean partial = circleL.coverage() < 1 || circleR.coverage() < 1;
        boolean short_ = (left != null && circleL.minReach() < CircularityTest.SHORT_REACH)
                || (right != null && circleR.minReach() < CircularityTest.SHORT_REACH);
        if (short_) {
            text.append("\nFalls short of full travel in some directions, so games may not register a full tilt there.");
        }
        if (partial) {
            text.append("\nSome directions were not covered; rotate the stick all the way around for a complete result.");
        }
        text.append("\nAverage error: how far the outline strays from a perfect circle (0% is perfect).");
        circularityResult.setText(text.toString());
        setResultStyle(circularityResult, short_ ? Styles.WARNING : Styles.SUCCESS);
    }

    private static String circularityLine(String name, CircularityTest t) {
        if (t.coverage() == 0) return null;
        long min = Math.round(t.minReach() * 100), max = Math.round(t.maxReach() * 100);
        String reach = min == max ? min + "%" : min + "–" + max + "%";
        return String.format("%s: average error %.1f%%, reach %s, %.0f%% of directions",
                name, t.averageError() * 100, reach, t.coverage() * 100);
    }

    private void toggleTriggerTest() {
        PadItem sel = picker.getValue();
        if (service == null || sel == null) return;
        show(buttonsTab);
        if (triggerTestFrom != 0) {
            finishTriggerTest(service.sdlNanos());
            return;
        }
        GamepadState s = service.snapshot().stream().filter(p -> p.id() == sel.id()).findFirst().orElse(null);
        if (s == null) return;
        travelL = travelR = null;
        setResultStyle(triggerResult, null);
        if (!s.triggers()) {
            triggerResult.setText("This controller has no triggers.");
            return;
        }
        triggerTestFrom = Math.max(1, service.sdlNanos());
        triggerL.clear();
        triggerR.clear();
        triggerL.add(triggerTestFrom, s.axis(LEFT_TRIGGER));
        triggerR.add(triggerTestFrom, s.axis(RIGHT_TRIGGER));
        updateTriggerButton();
    }

    private void updateTriggerButton() {
        boolean running = triggerTestFrom != 0;
        triggerButton.setText(running ? "Finish trigger test" : "Test triggers");
        triggerButton.getStyleClass().remove(Styles.ACCENT);
        if (running) triggerButton.getStyleClass().add(Styles.ACCENT);
    }

    /** Shows how far the running test is, and ends it once both triggers are done. */
    private void updateTriggerTest(GamepadState s, long now) {
        TriggerTest.Progress l = triggerL.progress(now), r = triggerR.progress(now);
        if (l.done() && r.done()) {
            finishTriggerTest(now);
            return;
        }
        triggerResult.setText("Pull each trigger slowly all the way, taking about 2 seconds, then let go of it. Do it "
                + TriggerTest.PULLS + " times.\n" + triggerProgress(s.triggerName(0), l) + "\n"
                + triggerProgress(s.triggerName(1), r));
    }

    private static String triggerProgress(String name, TriggerTest.Progress p) {
        return name + ": " + Math.min(p.pulls(), TriggerTest.PULLS) + " of " + TriggerTest.PULLS
                + (p.pulls() >= TriggerTest.PULLS ? p.done() ? ", done" : ", let go of it"
                : p.tooFast() ? ". That was too fast to count" : "");
    }

    private void finishTriggerTest(long now) {
        triggerTestFrom = 0;
        updateTriggerButton();
        PadItem sel = picker.getValue();
        GamepadState s = sel == null ? null
                : service.snapshot().stream().filter(p -> p.id() == sel.id()).findFirst().orElse(null);
        if (s == null) return;
        travelL = triggerL.result(now);
        travelR = triggerR.result(now);
        triggerResult.setText(triggerLine(s, 0, travelL) + "\n" + triggerLine(s, 1, travelR));
        boolean problem = false;
        for (TriggerResult r : Arrays.asList(travelL, travelR)) {
            problem |= r != null && (!r.problems().isEmpty() || !r.full());
        }
        setResultStyle(triggerResult, problem ? Styles.WARNING
                : travelL == null || travelR == null ? null : Styles.SUCCESS);
    }

    private static String triggerLine(GamepadState s, int side, TriggerResult r) {
        String name = s.triggerName(side);
        if (r == null) return name + ": no result, it needs " + TriggerTest.PULLS + " slow pulls.";
        List<String> found = new ArrayList<>();
        if (r.digital()) {
            found.add("only reports 0% or 100%, like a button" + (s.isNintendo() ? ", which is normal here"
                    : ". Some controllers are made that way"));
        }
        found.addAll(r.problems());
        if (!r.full()) found.add(String.format("reaches only %.0f%%", r.furthest() * 100));
        return name + ": " + (found.isEmpty() ? "smooth, and returns to 0." : String.join("; ", found) + ".");
    }

    private void measurePollingRate() {
        if (service == null || rateRunning) return;
        show(sticksTab);
        PadItem sel = picker.getValue();
        if (sel == null) {
            rateResult.setText("No controller selected.");
            return;
        }
        rate = null;
        rateRunning = true;
        rateButton.setDisable(true);
        rateResult.setText("Measuring… keep both sticks moving in circles.");
        setResultStyle(rateResult, null);
        service.measurePollingRate(sel.id(), RATE_TEST_NANOS, r -> Platform.runLater(() -> showPollingRate(sel.id(), r)));
    }

    private void showPollingRate(int id, PollingRate r) {
        rateRunning = false;
        rateButton.setDisable(false);
        if (r == null) {
            rateResult.setText("The controller disconnected during the measurement.");
            setResultStyle(rateResult, Styles.DANGER);
        } else if (!Objects.equals(id, lastSelectedId)) {
            rateResult.setText(RATE_HINT);      // it measured a controller that's no longer selected
            setResultStyle(rateResult, null);
        } else if (!r.usable()) {
            rateResult.setText("Not enough input to measure. Keep the sticks moving for the whole 4 seconds.");
            setResultStyle(rateResult, Styles.WARNING);
        } else {
            rate = r;
            rateResult.setText(String.format(
                    "%.0f Hz: a report every %.2f ms%nRange %.2f–%.2f ms, jitter %.2f ms, %d reports",
                    r.hz(), r.medianMs(), r.minMs(), r.maxMs(), r.jitterMs(), r.reports()));
            setResultStyle(rateResult, Styles.SUCCESS);
        }
    }

    private static void setResultStyle(Label label, String style) {
        label.getStyleClass().removeAll(Styles.SUCCESS, Styles.WARNING, Styles.DANGER);
        if (style != null) label.getStyleClass().add(style);
    }

    private void resetOrientation() {
        show(motionTab);
        PadItem sel = picker.getValue();
        if (service != null && sel != null) service.resetOrientation(sel.id());
    }

    private void restartButtonTest() {
        show(buttonsTab);
        PadItem sel = picker.getValue();
        if (sel == null) return;
        ButtonTest t = buttonTests.get(sel.id());
        if (t != null) t.clear();
        logDirty = true;
    }

    private void resetPeaks() {
        show(buttonsTab);
        peakL = peakR = 0;
    }

    private void resetRaw() {
        PadItem sel = picker.getValue();
        if (service != null && sel != null) service.resetActivity(sel.id());
    }

    /** Opens the mapping wizard for the selected device. */
    private void map(Window owner) {
        PadItem sel = picker.getValue();
        if (service == null || sel == null) return;
        service.mapping(sel.id(), known -> Platform.runLater(() ->
                service.joysticks().stream().filter(j -> j.id() == sel.id()).findFirst().ifPresent(device ->
                        MappingWindow.show(owner, service, device, known, () -> {
                            remapped(device.id());
                            showStatus("Mapping saved. PadLab uses it whenever this controller is connected.",
                                    Styles.SUCCESS);
                        }))));
    }

    private void copyMapping() {
        withSelected(id -> service.mapping(id, mapping -> Platform.runLater(() -> {
            if (mapping.isEmpty()) {
                showStatus("SDL has no mapping for this controller", Styles.WARNING);
                return;
            }
            ClipboardContent c = new ClipboardContent();
            c.putString(mapping);
            Clipboard.getSystemClipboard().setContent(c);
            showStatus("Mapping copied, in SDL's gamecontrollerdb.txt format", Styles.SUCCESS);
        })));
    }

    private void forgetMapping(Window owner) {
        PadItem sel = picker.getValue();
        if (sel == null) return;
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "SDL's own mapping is used again, if it has one. "
                + "To keep a copy of yours, cancel and choose \"Copy mapping\" first.");
        ask.initOwner(owner);
        ask.setTitle("Forget mapping");
        ask.setHeaderText("Forget your mapping for " + sel.name() + "?");
        ((Button) ask.getDialogPane().lookupButton(ButtonType.OK)).setText("Forget");
        if (ask.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        service.forgetMapping(sel.id(), error -> Platform.runLater(() -> {
            remapped(sel.id());
            if (error != null) showStatus(error, Styles.DANGER);
            else showStatus("Mapping forgotten", Styles.SUCCESS);
        }));
    }

    /** Clears the results of a controller, and any others of its kind: they went by the old mapping. */
    private void remapped(int id) {
        MappingKey key = service.joysticks().stream().filter(j -> j.id() == id).map(JoystickState::key)
                .findFirst().orElse(null);
        for (JoystickState j : service.joysticks()) {
            if (!j.key().equals(key)) continue;
            buttonTests.remove(j.id());
            histories.remove(j.id());
        }
        if (Objects.equals(lastSelectedId, id)) lastSelectedId = null;     // clears the rest on the next frame
    }

    private void rumble() {
        show(rumbleTab);
        withSelected(id -> service.rumble(id, lowMotor.getValue(), highMotor.getValue(),
                1000, err -> showRumble(err, "Rumbling")));
    }

    private void rumbleTriggers() {
        show(rumbleTab);
        withSelected(id -> service.rumbleTriggers(id, lowMotor.getValue(), highMotor.getValue(),
                1000, err -> showRumble(err, "Trigger motors running")));
    }

    private static Label subheading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add(Styles.TEXT_BOLD);
        return l;
    }

    private static Node labelled(String text, Slider slider) {
        Label l = new Label(text);
        l.getStyleClass().add(Styles.TEXT_SMALL);
        return new VBox(2, l, slider);
    }

    private static Label mono() {
        Label l = new Label();
        l.setStyle(MONO);
        return l;
    }

    // ------------------------------------------------------------------ per-frame update

    private void tick(long now) {
        List<GamepadState> pads = service.snapshot();
        List<JoystickState> joysticks = service.joysticks();
        syncPicker(pads, joysticks);

        PadItem sel = picker.getValue();
        rawOnly.set(sel != null && !sel.gamepad());
        mapped.set(sel != null && joysticks.stream().anyMatch(j -> j.id() == sel.id() && j.mapped()));
        JoystickState raw = sel == null ? null
                : joysticks.stream().filter(j -> j.id() == sel.id()).findFirst().orElse(null);
        if (rawButton.isSelected()) {
            if (raw != null) rawView.draw(raw);
            else if (sel == null) rawView.drawMessage(CONNECT, CONNECT_DETAIL);
        }
        GamepadState s = sel == null ? null
                : pads.stream().filter(p -> p.id() == sel.id()).findFirst().orElse(null);

        // Button presses for every controller, so switching back keeps each one's results
        for (GamepadService.ButtonEvent e : service.takeButtonEvents()) {
            buttonTests.computeIfAbsent(e.id(), k -> new ButtonTest()).record(e.button(), e.down(), e.timestamp());
            if (sel != null && e.id() == sel.id()) logDirty = true;
        }
        Set<Integer> connected = pads.stream().map(GamepadState::id).collect(Collectors.toSet());
        buttonTests.keySet().retainAll(connected);
        // Stick and trigger history for the graph, for every controller
        long sdlNow = service.sdlNanos();
        histories.keySet().retainAll(connected);
        for (GamepadState p : pads) {
            if (histories.containsKey(p.id())) continue;
            AxisHistory h = new AxisHistory();
            for (int a = 0; a < AXIS_COUNT; a++) h.add(a, 0, p.axes()[a]);   // the value so far
            histories.put(p.id(), h);
        }
        for (GamepadService.AxisEvent e : service.takeAxisEvents()) {
            AxisHistory h = histories.get(e.id());
            if (h != null) h.add(e.axis(), e.timestamp(), e.value());
            if (triggerTestFrom != 0 && e.timestamp() >= triggerTestFrom && Objects.equals(e.id(), lastSelectedId)) {
                if (e.axis() == LEFT_TRIGGER) triggerL.add(e.timestamp(), AxisHistory.scale(e.value()));
                else if (e.axis() == RIGHT_TRIGGER) triggerR.add(e.timestamp(), AxisHistory.scale(e.value()));
            }
        }

        for (GamepadState p : pads) {      // triggers are axes, so they're read from the live state
            ButtonTest t = buttonTests.computeIfAbsent(p.id(), k -> new ButtonTest());
            t.trigger(0, p.axis(LEFT_TRIGGER));
            t.trigger(1, p.axis(RIGHT_TRIGGER));
        }

        if (!Objects.equals(lastSelectedId, sel == null ? null : sel.id())) {
            lastSelectedId = sel == null ? null : sel.id();
            peakL = peakR = 0;
            rumbleResult.setText("");
            circleL.clear();
            circleR.clear();
            if (circularityRunning) toggleCircularityTest();
            circularityResult.setText("Rotate each stick around its edge to trace its outer range.");
            setResultStyle(circularityResult, null);
            // Results belong to the controller they were measured on
            triggerTestFrom = 0;
            travelL = travelR = null;
            updateTriggerButton();
            triggerResult.setText(TRIGGER_HINT);
            setResultStyle(triggerResult, null);
            drift = null;
            driftEnds = 0;
            showSuggestedDeadzones();
            driftResult.setText(DRIFT_HINT);
            setResultStyle(driftResult, null);
            rate = null;
            if (!rateRunning) {
                rateResult.setText(RATE_HINT);
                setResultStyle(rateResult, null);
            }
            logDirty = true;
            pauseButton.setSelected(false);
        }

        if (s == null) {
            info.setText(raw == null ? "" : raw.typeName() + "  ·  " + raw.vidPid());
            rawFacts.setText(raw == null ? "" : raw.name() + "\nType: " + raw.typeName() + "\nUSB ID: " + raw.vidPid()
                    + "\nInputs: " + raw.inputs());
            view.drawMessage(CONNECT, CONNECT_DETAIL);
            graphView.drawMessage(CONNECT, CONNECT_DETAIL);
            leftReadout.setText("");
            rightReadout.setText("");
            triggerReadout.setText("");
            updateTabs(null);
            showMotion(null);
            touchReadout.setText("");
            showButtons(null, null);
            return;
        }

        info.setText(String.join("  ·  ", s.type().isEmpty() ? "generic" : s.type(), s.vidPid(), s.powerText()));

        peakL = Math.max(peakL, s.axis(LEFT_TRIGGER));
        peakR = Math.max(peakR, s.axis(RIGHT_TRIGGER));
        if (circularityRunning) {
            circleL.add(s.axis(LEFT_X), s.axis(LEFT_Y));
            circleR.add(s.axis(RIGHT_X), s.axis(RIGHT_Y));
            showCircularity();
        }
        if (triggerTestFrom != 0) updateTriggerTest(s, sdlNow);
        boolean traced = circularityRunning || circleL.coverage() > 0 || circleR.coverage() > 0;
        if (graphButton.isSelected()) {
            boolean paused = pausedHistory != null;
            graphView.draw(s, paused ? pausedHistory : histories.get(s.id()), paused ? pausedAt : sdlNow,
                    graphSeconds.getValue(), zoomButton.isSelected(), deadzone.getValue(), paused);
        } else {
            view.draw(s, deadzone.getValue(), peakL, peakR,
                    traced ? circleL.reach() : null, traced ? circleR.reach() : null);
        }

        double magL = Math.hypot(s.axis(LEFT_X), s.axis(LEFT_Y));
        double magR = Math.hypot(s.axis(RIGHT_X), s.axis(RIGHT_Y));
        leftReadout.setText(String.format("Left   x %+6.3f  y %+6.3f  %5.1f%%", s.axis(LEFT_X), s.axis(LEFT_Y), magL * 100));
        rightReadout.setText(String.format("Right  x %+6.3f  y %+6.3f  %5.1f%%", s.axis(RIGHT_X), s.axis(RIGHT_Y), magR * 100));
        triggerReadout.setText(String.format("L %5.1f%%  peak %5.1f%%%nR %5.1f%%  peak %5.1f%%",
                s.axis(LEFT_TRIGGER) * 100, peakL * 100, s.axis(RIGHT_TRIGGER) * 100, peakR * 100));

        showButtons(s, buttonTests.get(s.id()));

        updateTabs(s);
        showMotion(s.motion());
        showTouchpad(s);

        if (driftEnds != 0) {
            driftMaxL = Math.max(driftMaxL, magL);
            driftMaxR = Math.max(driftMaxR, magR);
            if (now >= driftEnds) {
                driftEnds = 0;
                finishDriftTest();
            }
        }
    }

    /** The checklist chips, and the log when it has changed. */
    private void showButtons(GamepadState s, ButtonTest t) {
        if (s == null) {
            checklist.getChildren().clear();
            chips.clear();
            checklistKey = null;
            checklistSummary.setText("No controller");
            logSummary.setText("");
            log.getItems().clear();
            logDirty = true;
            return;
        }
        String key = s.id() + Arrays.toString(s.present()) + s.triggers();
        if (!key.equals(checklistKey)) {
            checklistKey = key;
            chips.clear();
            for (int b : ButtonTest.ORDER) {
                boolean has = b == LT || b == RT ? s.triggers() : s.present()[b];
                if (!has) continue;
                String name = b == LT ? s.triggerName(0) : b == RT ? s.triggerName(1) : s.buttonName(b);
                chips.add(new Chip(new Label(name), b));
            }
            checklist.getChildren().setAll(chips.stream().map(Chip::label).toList());
        }

        int done = 0;
        for (Chip chip : chips) {
            int b = chip.button();
            boolean pressed, tested, chatter;
            if (b == LT || b == RT) {
                int side = b == LT ? 0 : 1;
                pressed = s.axis(side == 0 ? LEFT_TRIGGER : RIGHT_TRIGGER) >= ButtonTest.TRIGGER_TESTED;
                tested = t.triggerTested(side);
                chatter = false;
            } else {
                pressed = s.pressed(b);
                tested = t.tested(b);
                chatter = t.chatter(b) > 0;
            }
            if (tested) done++;
            String style = pressed ? CHIP_PRESSED : chatter ? CHIP_CHATTER : tested ? CHIP_TESTED : CHIP_IDLE;
            if (!style.equals(chip.label().getStyle())) chip.label().setStyle(style);
        }
        boolean all = !chips.isEmpty() && done == chips.size();
        int chattering = (int) chips.stream().filter(c -> c.button() >= 0 && t.chatter(c.button()) > 0).count();
        checklistSummary.setText(chips.isEmpty() ? "This controller reports no buttons"
                : !all ? done + " of " + chips.size() + " tested"
                : chattering == 0 ? "All " + done + " work"
                : "All " + done + " tested, " + chattering + " chatter" + (chattering == 1 ? "s" : ""));
        setResultStyle(checklistSummary, !all ? null : chattering == 0 ? Styles.SUCCESS : Styles.WARNING);

        if (!logDirty) return;
        logDirty = false;
        List<LogRow> rows = t.entries().stream().map(e -> logRow(s, e)).toList();
        log.getItems().setAll(rows);
        if (t.presses() == 0) {
            logSummary.setText("Every press and release shows here, newest first.");
            setResultStyle(logSummary, null);
        } else if (t.chatterTotal() == 0) {
            logSummary.setText(t.presses() + (t.presses() == 1 ? " press" : " presses") + ", no chatter");
            setResultStyle(logSummary, Styles.SUCCESS);
        } else {
            String which = Arrays.stream(ButtonTest.ORDER).filter(b -> b >= 0 && t.chatter(b) > 0)
                    .mapToObj(b -> s.buttonName(b) + " ×" + t.chatter(b)).collect(Collectors.joining(", "));
            logSummary.setText(String.format("%d presses, %d chatter: %s", t.presses(), t.chatterTotal(), which));
            setResultStyle(logSummary, Styles.WARNING);
        }
    }

    /** "  4.040  press    A  chatter 6 ms": time, what happened, which button, details. */
    private static LogRow logRow(GamepadState s, ButtonTest.Entry e) {
        String head = String.format("%7.3f  %-7s  %s", e.time() / 1e9, e.down() ? "press" : "release",
                s.buttonName(e.button()));
        if (!e.down()) {
            return new LogRow(head + (e.held() >= 0 ? String.format("  %d ms", e.held() / 1_000_000) : ""), false);
        }
        return new LogRow(head + (e.chatter() ? String.format("  chatter %.0f ms", e.gap() / 1e6) : ""), e.chatter());
    }

    private void showMotion(GamepadState.Motion m) {
        resetOrientation.setDisable(m == null);
        if (m == null) {
            motionView.drawMessage("No motion sensors on this controller");
            motionReadout.setText("");
            motionInfo.setText("");
            return;
        }
        motionView.draw(m.quaternion());
        StringBuilder t = new StringBuilder("            pitch    yaw   roll\n");
        if (m.hasGyro()) {
            t.append(String.format("Rate °/s   %+6.1f %+6.1f %+6.1f%n",
                    round(Math.toDegrees(m.gyro()[0]), 1), round(Math.toDegrees(m.gyro()[1]), 1),
                    round(Math.toDegrees(m.gyro()[2]), 1)));
        }
        t.append(String.format("Angle °    %+6.0f %+6.0f %+6.0f%n", round(m.pitch(), 0), round(m.yaw(), 0), round(m.roll(), 0)));
        if (m.hasAccel()) {
            t.append(String.format("                x      y      z%nAccel m/s² %+6.2f %+6.2f %+6.2f",
                    round(m.accel()[0], 2), round(m.accel()[1], 2), round(m.accel()[2], 2)));
        }
        motionReadout.setText(t.toString().stripTrailing());
        motionInfo.setText(sensorSummary(m));
    }

    /** Rounds to the given decimals, without the "-0" that tiny negative values would print. */
    private static double round(double v, int decimals) {
        double scale = Math.pow(10, decimals);
        return Math.round(v * scale) / scale + 0.0;
    }

    private static String sensorSummary(GamepadState.Motion m) {
        String gyro = m.hasGyro() ? "Gyroscope" + rate(m.gyroRate()) : null;
        String accel = m.hasAccel() ? "accelerometer" + rate(m.accelRate()) : null;
        String sensors = gyro != null && accel != null ? gyro + ", " + accel
                : gyro != null ? gyro + ", no accelerometer"
                : "Accelerometer" + rate(m.accelRate()) + ", no gyroscope";
        String drift = m.hasGyro() && m.hasAccel()
                ? " Tilt is corrected by gravity; yaw drifts slowly, so reset it now and then."
                : m.hasGyro() ? " Without an accelerometer, all three angles drift." : "";
        return sensors + "." + drift;
    }

    private static String rate(float hz) {
        return hz > 0 ? String.format(" (%.0f Hz)", hz) : "";
    }

    private void showTouchpad(GamepadState s) {
        if (s.touchpads() == 0) {
            touchReadout.setText("No touchpad on this controller.");
            return;
        }
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < s.fingers().length; i++) {
            GamepadState.Finger f = s.fingers()[i];
            if (!f.down()) continue;
            if (!t.isEmpty()) t.append('\n');
            t.append(String.format("Finger %d  x %.2f  y %.2f  %3.0f%%", i + 1, f.x(), f.y(), f.pressure() * 100));
        }
        touchReadout.setText(t.isEmpty() ? "Touch the touchpad: each finger shows on the controller." : t.toString());
    }

    private void finishDriftTest() {
        drift = new DriftResult(driftMaxL, driftMaxR, deadzone.getValue());
        String verdict;
        String style;
        switch (drift.verdict()) {
            case NONE -> {
                verdict = "No drift.";
                style = Styles.SUCCESS;
            }
            case HIDDEN_BY_DEADZONE -> {
                verdict = "Some drift, hidden by your " + Math.round(drift.deadzone() * 100) + "% dead zone.";
                style = Styles.WARNING;
            }
            default -> {
                verdict = "Drift is larger than your " + Math.round(drift.deadzone() * 100) + "% dead zone.";
                style = Styles.DANGER;
            }
        }
        driftResult.setText(String.format("Max at rest: left %.1f%%, right %.1f%%. %s",
                driftMaxL * 100, driftMaxR * 100, verdict));
        driftResult.getStyleClass().removeAll(Styles.SUCCESS, Styles.WARNING, Styles.DANGER);
        driftResult.getStyleClass().add(style);
        showSuggestedDeadzones();
    }

    /** What the drift test suggests, or nothing if it hasn't been run. */
    private void showSuggestedDeadzones() {
        deadzoneHint.setVisible(drift != null);
        copyDeadzones.setVisible(drift != null && drift.tooFarOff().size() < 2);
        if (drift == null) return;
        List<String> text = new ArrayList<>();
        List<String> values = new ArrayList<>();
        drift.suggestedLeft().ifPresent(p -> values.add("left " + p + "%"));
        drift.suggestedRight().ifPresent(p -> values.add("right " + p + "%"));
        if (!values.isEmpty()) text.add("Suggested dead zone: " + String.join(", ", values) + ".");
        if (!drift.tooFarOff().isEmpty()) {
            text.add(drift.tooFarOffText() + " Reconnect the controller without touching the sticks and test again; "
                    + "if nothing changes, the stick is probably worn or faulty.");
        }
        deadzoneHint.setText(String.join("\n", text));
    }

    private void copyDeadzones() {
        PadItem sel = picker.getValue();
        if (drift == null || sel == null) return;
        ClipboardContent c = new ClipboardContent();
        c.putString(drift.suggestionText(sel.name()));
        Clipboard.getSystemClipboard().setContent(c);
        showStatus("Dead zones copied", Styles.SUCCESS);
    }

    /** Lists the gamepads first, then the devices that aren't gamepads. */
    private void syncPicker(List<GamepadState> pads, List<JoystickState> joysticks) {
        List<PadItem> items = new ArrayList<>();
        for (GamepadState p : pads) items.add(new PadItem(p.id(), p.name(), true));
        for (JoystickState j : joysticks) {
            if (!j.gamepad()) items.add(new PadItem(j.id(), j.name(), false));
        }
        if (items.equals(picker.getItems())) return;
        PadItem previous = picker.getValue();
        PadItem keep = previous == null ? null
                : items.stream().filter(i -> i.id() == previous.id()).findFirst().orElse(null);
        // Some keyboards and mice also show up as joysticks. If one was selected only because
        // nothing else was connected, a gamepad takes over when it's plugged in.
        if (keep != null && !keep.gamepad() && !pickedByUser && items.getFirst().gamepad()) keep = null;
        syncingPicker = true;
        picker.getItems().setAll(items);
        picker.setValue(keep != null ? keep : items.isEmpty() ? null : items.getFirst());
        syncingPicker = false;
        if (keep == null) pickedByUser = false;
    }

    private void withSelected(java.util.function.IntConsumer action) {
        PadItem sel = picker.getValue();
        if (sel == null) {
            rumbleResult.setText("No controller selected.");
        } else {
            action.accept(sel.id());
        }
    }

    private void showRumble(String error, String okText) {
        Platform.runLater(() -> {
            rumbleResult.getStyleClass().removeAll(Styles.SUCCESS, Styles.DANGER);
            if (error == null) {
                rumbleResult.setText(okText + "…");
                rumbleResult.getStyleClass().add(Styles.SUCCESS);
            } else {
                rumbleResult.setText("Not supported: " + (error.isBlank() ? "this controller has no motors" : error));
                rumbleResult.getStyleClass().add(Styles.DANGER);
            }
        });
    }
}
