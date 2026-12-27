/*
 * Address table for the SDL3 functions PadLab calls, linked into native builds.
 *
 * GraalVM exports only its own symbols from the executable, so SDL functions
 * linked in statically cannot be found with dlsym(). Java calls
 * padlab_sdl_symbol() directly (via @CFunction) to get their addresses instead.
 * Referencing each function here also keeps it from being dropped by the linker.
 *
 * Keep this list in sync with the fn(...) calls in Sdl3.java.
 */
#include <string.h>
#include <SDL3/SDL.h>

#define E(fn) { #fn, (void *) fn }

static const struct { const char *name; void *addr; } TABLE[] = {
    E(SDL_Init), E(SDL_Quit), E(SDL_GetError), E(SDL_SetHint), E(SDL_free),
    E(SDL_PollEvent), E(SDL_GetVersion), E(SDL_GetTicksNS),
    E(SDL_GetGamepads), E(SDL_OpenGamepad), E(SDL_CloseGamepad),
    E(SDL_GamepadConnected), E(SDL_UpdateGamepads),
    E(SDL_GetGamepadID), E(SDL_GetGamepadName), E(SDL_GetGamepadType),
    E(SDL_GetGamepadStringForType), E(SDL_GetGamepadVendor), E(SDL_GetGamepadProduct),
    E(SDL_GetGamepadPowerInfo), E(SDL_GetGamepadAxis), E(SDL_GetGamepadButton),
    E(SDL_GamepadHasButton), E(SDL_GamepadHasAxis),
    E(SDL_RumbleGamepad), E(SDL_RumbleGamepadTriggers),
    E(SDL_GamepadHasSensor), E(SDL_SetGamepadSensorEnabled), E(SDL_GetGamepadSensorDataRate),
    E(SDL_GetNumGamepadTouchpads), E(SDL_GetNumGamepadTouchpadFingers), E(SDL_GetGamepadTouchpadFinger),
    E(SDL_GetJoysticks), E(SDL_OpenJoystick), E(SDL_CloseJoystick), E(SDL_JoystickConnected),
    E(SDL_GetJoystickName), E(SDL_GetJoystickType), E(SDL_GetJoystickVendor), E(SDL_GetJoystickProduct),
    E(SDL_GetNumJoystickAxes), E(SDL_GetNumJoystickButtons), E(SDL_GetNumJoystickHats),
    E(SDL_GetJoystickAxis), E(SDL_GetJoystickButton), E(SDL_GetJoystickHat),
    E(SDL_GetPlatform), E(SDL_GetJoystickGUIDForID), E(SDL_GetGamepadMappingForID),
    E(SDL_AddGamepadMapping), E(SDL_AddGamepadMappingsFromFile), E(SDL_ReloadGamepadMappings),
};

void *padlab_sdl_symbol(const char *name) {
    for (size_t i = 0; i < sizeof TABLE / sizeof TABLE[0]; i++) {
        if (strcmp(TABLE[i].name, name) == 0) {
            return TABLE[i].addr;
        }
    }
    return NULL;
}
