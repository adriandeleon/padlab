package dev.padlab;

import atlantafx.base.theme.Styles;
import javafx.application.ColorScheme;
import javafx.application.HostServices;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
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

import java.util.Map;
import java.util.stream.Collectors;

/** About PadLab: versions, environment and licenses. */
public final class AboutWindow {

    private AboutWindow() {
    }

    public static void show(Window owner, GamepadService service, HostServices hosts) {
        Stage stage = new Stage(StageStyle.EXTENDED);
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("About " + AppInfo.NAME);
        stage.setResizable(false);
        stage.getIcons().setAll(AppInfo.icons());
        HeaderBar.setSystemColorScheme(stage, ColorScheme.DARK);

        // Header: title in the middle, system buttons on the side
        Label headerTitle = new Label("About " + AppInfo.NAME);
        headerTitle.getStyleClass().add(Styles.TEXT_BOLD);
        HeaderBar header = new HeaderBar();
        header.setCenter(headerTitle);
        header.setPadding(new Insets(4, 8, 4, 8));

        // Overview
        Label name = new Label(AppInfo.NAME);
        name.getStyleClass().add(Styles.TITLE_1);
        Label version = new Label("Version " + AppInfo.version());
        version.getStyleClass().add(Styles.TEXT_MUTED);
        Label tagline = new Label(AppInfo.TAGLINE + ". Shows every button, stick and trigger live, "
                + "checks for stick drift and tests rumble.");
        tagline.setWrapText(true);
        tagline.setMinHeight(Region.USE_PREF_SIZE);   // wrap instead of cutting off with "…"

        ImageView icon = new ImageView(new Image(
                AboutWindow.class.getResourceAsStream("/icons/padlab-128.png"), 72, 72, true, true));
        VBox titles = new VBox(2, name, version);
        titles.setAlignment(Pos.CENTER_LEFT);
        HBox identity = new HBox(16, icon, titles);
        identity.setAlignment(Pos.CENTER_LEFT);

        Label author = new Label("By " + AppInfo.AUTHOR);
        Hyperlink homepage = new Hyperlink(AppInfo.HOMEPAGE);
        homepage.setOnAction(e -> hosts.showDocument(AppInfo.HOMEPAGE));
        homepage.setPadding(Insets.EMPTY);
        Label license = new Label(AppInfo.COPYRIGHT + ". Free and open source under the MIT License.");
        license.setWrapText(true);
        license.setMinHeight(Region.USE_PREF_SIZE);
        license.getStyleClass().add(Styles.TEXT_MUTED);

        Map<String, String> details = AppInfo.details(service);
        GridPane grid = new GridPane(16, 6);
        int row = 0;
        for (var e : details.entrySet()) {
            Label k = new Label(e.getKey());
            k.getStyleClass().add(Styles.TEXT_MUTED);
            Label v = new Label(e.getValue());
            v.setWrapText(true);
            grid.addRow(row++, k, v);
        }

        VBox overview = new VBox(10, identity, tagline, new VBox(2, author, homepage), license,
                new Separator(), grid);
        overview.setPadding(new Insets(20));

        TabPane tabs = new TabPane(
                new Tab("About", overview),
                new Tab("License", licenseText(AppInfo.resourceText("licenses/LICENSE"))),
                new Tab("Third-party", licenseText(AppInfo.resourceText("licenses/THIRD-PARTY-NOTICES.md"))));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        // Footer
        Button copy = new Button("Copy details");
        copy.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(details.entrySet().stream()
                    .map(d -> d.getKey() + ": " + d.getValue())
                    .collect(Collectors.joining("\n")));
            Clipboard.getSystemClipboard().setContent(c);
            copy.setText("Copied");
        });
        Button close = new Button("Close");
        close.getStyleClass().add(Styles.ACCENT);
        close.setDefaultButton(true);
        close.setOnAction(e -> stage.close());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8, copy, spacer, close);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(12, 16, 16, 16));

        BorderPane root = new BorderPane(tabs);
        root.setTop(header);
        root.setBottom(footer);

        Scene scene = new Scene(root, 600, 600);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) stage.close();
        });
        stage.setScene(scene);
        stage.show();
    }

    private static TextArea licenseText(String text) {
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
        return area;
    }
}
