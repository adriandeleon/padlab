package dev.padlab;

import javafx.scene.image.Image;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Version and environment details for the About window and bug reports. */
public final class AppInfo {

    public static final String NAME = "PadLab";
    public static final String TAGLINE = "Cross-platform game controller tester";
    public static final String AUTHOR = "Adrián Arturo De León Saldivar";
    public static final String HOMEPAGE = "https://editora-project.dev";
    public static final String COPYRIGHT = "Copyright © 2026 " + AUTHOR;

    private static final Properties PROPS = load();

    private AppInfo() {
    }

    public static String version() {
        return PROPS.getProperty("version", "dev");
    }

    public static boolean isNativeImage() {
        return "runtime".equals(System.getProperty("org.graalvm.nativeimage.imagecode"));
    }

    /** Ordered name → value pairs describing this build and the machine it runs on. */
    public static Map<String, String> details(GamepadService service) {
        Map<String, String> d = new LinkedHashMap<>();
        d.put(NAME, version());
        d.put("Build", isNativeImage()
                ? "Native executable (GraalVM " + System.getProperty("java.vm.version", "?") + ")"
                : "JVM (" + System.getProperty("java.vm.name", "Java") + " " + Runtime.version() + ")");
        d.put("JavaFX", System.getProperty("javafx.runtime.version",
                PROPS.getProperty("javafx.version", "?")));
        d.put("AtlantaFX", PROPS.getProperty("atlantafx.version", "?"));
        if (service != null) {
            d.put("SDL", service.sdlVersion() + " (" + service.sdlLocation() + ")");
        } else {
            d.put("SDL", "not loaded");
        }
        d.put("OS", System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        return d;
    }

    /** The app icon in every bundled size, for {@code Stage.getIcons()}. */
    public static List<Image> icons() {
        List<Image> icons = new ArrayList<>();
        for (int size : new int[]{16, 24, 32, 48, 64, 128, 256, 512}) {
            InputStream in = AppInfo.class.getResourceAsStream("/icons/padlab-" + size + ".png");
            if (in != null) icons.add(new Image(in));
        }
        return icons;
    }

    /** Reads a bundled text resource such as {@code licenses/LICENSE}. */
    public static String resourceText(String path) {
        try (InputStream in = AppInfo.class.getResourceAsStream("/" + path)) {
            if (in == null) return "(" + path + " is missing from this build)";
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream("/padlab.properties")) {
            if (in != null) p.load(in);
        } catch (IOException ignored) {
            // fall back to defaults
        }
        return p;
    }
}
