package dev.padlab;

import javafx.application.Application;

/**
 * Plain main class, so JavaFX can run from the class path (needed by StaticFX's
 * mobile builds and by IDEs) without the "JavaFX runtime components are missing" error.
 */
public final class Launcher {
    public static void main(String[] args) {
        Application.launch(PadLabApp.class, args);
    }
}
