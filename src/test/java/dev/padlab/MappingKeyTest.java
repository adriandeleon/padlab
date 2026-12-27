package dev.padlab;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The text of a mapping, and the file they're kept in. */
class MappingKeyTest {

    private static final String GUID = "030000004f0400000204000011010000";
    private static final MappingKey KEY = MappingKey.of(
            HexFormat.of().parseHex("0300bdea4f0400000204000011010000"), "Linux");

    private static Map<MappingTarget, Binding> bindings() {
        Map<MappingTarget, Binding> m = new EnumMap<>(MappingTarget.class);
        m.put(MappingTarget.LEFT_Y, Binding.axis(1, true));
        m.put(MappingTarget.SOUTH, Binding.button(0));
        m.put(MappingTarget.DPAD_UP, Binding.hat(0, JoystickState.UP));
        m.put(MappingTarget.LEFT_TRIGGER, Binding.halfAxis(2, 1));
        return m;
    }

    @Test
    void takesTheChecksumOutOfTheGuid() {
        assertEquals(new MappingKey(GUID, 0xeabd, "Linux"), KEY);
        // An id that isn't a bus number and so on has none
        byte[] name = HexFormat.of().parseHex("78696e70757401000000000000000000");
        assertEquals("78696e70757401000000000000000000", MappingKey.of(name, "Windows").guid());
        assertEquals(0, MappingKey.of(name, "Windows").crc());
    }

    @Test
    void writesSdlsFormat() {
        assertEquals(GUID + ",Stick Deluxe,a:b0,dpup:h0.1,lefttrigger:+a2,lefty:a1~,crc:eabd,platform:Linux,",
                KEY.line("Stick, Deluxe\n", bindings(), "", false));
        assertEquals(GUID + ",Controller,a:b0,dpup:h0.1,lefttrigger:+a2,lefty:a1~,"
                        + "hint:!SDL_GAMECONTROLLER_USE_GAMECUBE_LABELS:=1,crc:eabd,platform:Linux,",
                KEY.line(" ", bindings(), "", true));
    }

    @Test
    void readsBackWhatItWrites() {
        assertEquals(bindings(), MappingKey.parse(KEY.line("Stick", bindings(), "", false)));
        assertEquals(Map.of(), MappingKey.parse(""));
        for (String odd : List.of("+a1~", "h0.3", "b", "x4", "")) assertNull(Binding.parse(odd), odd);
    }

    @Test
    void changingAMappingKeepsWhatTheWizardDoesNotAskFor() {
        String old = GUID + ",Pad,a:b0,b:b1,paddle1:b12,touchpad:b13,misc1:b14,-leftx:b20,+leftx:b21,type:ps4,"
                + "hint:!SOMETHING:=1,crc:eabd,platform:Linux,";
        Map<MappingTarget, Binding> m = MappingKey.parse(old);
        assertEquals(Map.of(MappingTarget.SOUTH, Binding.button(0), MappingTarget.EAST, Binding.button(1)), m);
        assertEquals("paddle1:b12,touchpad:b13,misc1:b14,-leftx:b20,+leftx:b21,type:ps4,", MappingKey.extras(old, m));
        m.put(MappingTarget.SOUTH, Binding.button(13));          // was the touchpad's
        m.put(MappingTarget.LEFT_X, Binding.axis(0, false));     // replaces the two buttons
        assertEquals("paddle1:b12,misc1:b14,type:ps4,", MappingKey.extras(old, m));
        assertTrue(KEY.line("Pad", m, MappingKey.extras(old, m), false)
                .endsWith(",leftx:a0,paddle1:b12,misc1:b14,type:ps4,crc:eabd,platform:Linux,"));
    }

    @Test
    void keepsAControlItCannotReadUntilItIsMappedAgain() {
        String old = GUID + ",Pad,a:b0,lefttrigger:+a2~,platform:Linux,";
        Map<MappingTarget, Binding> m = MappingKey.parse(old);
        assertEquals("lefttrigger:+a2~,", MappingKey.extras(old, m));
        m.put(MappingTarget.LEFT_TRIGGER, Binding.button(4));
        assertEquals("", MappingKey.extras(old, m));
        m.remove(MappingTarget.SOUTH);
        assertEquals("", MappingKey.extras(old, m), "one the player left unmapped stays that way");
    }

    @Test
    void matchesOnlyTheSameDeviceAndSystem() {
        assertTrue(KEY.matches(KEY.line("Stick", bindings(), "", false)));
        assertTrue(KEY.matches(GUID.toUpperCase() + ",Stick,a:b0,platform:Linux,"), "no checksum fits any");
        assertFalse(KEY.matches(GUID + ",Stick,a:b0,crc:1234,platform:Linux,"));
        assertFalse(KEY.matches(GUID + ",Stick,a:b0,crc:eabd,platform:Windows,"));
        assertFalse(KEY.matches("# " + GUID));
        assertFalse(KEY.matches(""));
    }

    @Test
    void replacesAndRemovesOneMappingAndKeepsTheRest(@TempDir Path dir) throws IOException {
        MappingFile file = new MappingFile(dir.resolve("new/gamecontrollerdb.txt"));
        assertFalse(file.contains(KEY));
        file.remove(KEY);
        assertFalse(file.exists(), "nothing to remove, so nothing to write");

        MappingKey other = new MappingKey(GUID, 0x1234, "Linux");
        file.put(KEY, KEY.line("Old", bindings(), "", false));
        file.put(other, other.line("Other", bindings(), "", false));
        file.put(KEY, KEY.line("New", bindings(), "", false));
        assertTrue(file.contains(KEY));
        List<String> lines = Files.readAllLines(file.path());
        assertEquals(3, lines.size());
        assertTrue(lines.get(0).startsWith("#"));
        assertTrue(lines.get(1).contains(",Other,"));
        assertTrue(lines.get(2).contains(",New,"));

        file.remove(KEY);
        assertFalse(file.contains(KEY));
        assertTrue(file.contains(other));
        try (var files = Files.list(file.path().getParent())) {
            assertEquals(1, files.count(), "no temporary file left");
        }
    }

    @Test
    void bindingsReadTheDeviceTheWayTheyWereMapped() {
        short[] axes = {-32768, 32767, 16384};
        byte[] hats = {JoystickState.UP | JoystickState.LEFT};
        boolean[] buttons = {false, true};
        JoystickState s = new JoystickState(1, false, "", 0, 0, 0, axes, axes, axes, buttons, buttons, hats, hats,
                KEY, false);
        assertEquals(1, Binding.button(1).pressed(s));
        assertEquals(0, Binding.button(0).pressed(s));
        assertEquals(1, Binding.hat(0, JoystickState.LEFT).pressed(s));
        assertEquals(0, Binding.hat(0, JoystickState.DOWN).pressed(s));
        assertEquals(0, Binding.axis(0, false).pressed(s));
        assertEquals(1, Binding.axis(0, true).pressed(s));
        assertEquals(1, Binding.axis(0, true).value(s));
        assertEquals(0.5, Binding.halfAxis(2, 1).pressed(s), 0.001);
        assertEquals(0, Binding.halfAxis(2, -1).pressed(s));
        assertEquals(0, Binding.button(9).pressed(s), "a number the device doesn't have");
    }
}
