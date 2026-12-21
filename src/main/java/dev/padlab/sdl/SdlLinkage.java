package dev.padlab.sdl;

/**
 * Whether SDL3 is linked into this executable. Set with {@code -Dpadlab.sdl.static=true}
 * when building the native image, and initialised at build time so GraalVM drops the
 * built-in path entirely from builds that don't link SDL3. Always false on the JVM.
 */
final class SdlLinkage {

    static final boolean STATIC = Boolean.getBoolean("padlab.sdl.static");

    private SdlLinkage() {
    }
}
