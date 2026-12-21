package dev.padlab.sdl;

import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.word.PointerBase;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.util.Optional;

/**
 * Finds the SDL3 functions linked into a native build, through the address table in
 * {@code src/main/c/padlab_sdl_table.c}. Only reachable in native images built with
 * {@code -Dpadlab.sdl.static=true}; never loaded on the JVM.
 * <p>
 * The table library is passed to the linker by the {@code sdl3-static-linux} Maven profile
 * rather than with {@code @CLibrary}, which GraalVM would link on every platform.
 */
final class BuiltInSdl {

    private BuiltInSdl() {
    }

    @CFunction(value = "padlab_sdl_symbol", transition = CFunction.Transition.NO_TRANSITION)
    private static native PointerBase symbol(CCharPointer name);

    static SymbolLookup lookup() {
        return name -> {
            try (CTypeConversion.CCharPointerHolder cName = CTypeConversion.toCString(name)) {
                long address = symbol(cName.get()).rawValue();
                return address == 0 ? Optional.empty() : Optional.of(MemorySegment.ofAddress(address));
            }
        };
    }
}
