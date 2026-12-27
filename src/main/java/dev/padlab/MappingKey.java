package dev.padlab;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which devices an SDL gamepad mapping is for. SDL maps kinds of device, not single ones: two
 * controllers of the same model share a mapping.
 *
 * @param guid     SDL's 32-digit id, without the checksum of the device's name
 * @param crc      that checksum, or 0 if there is none; it tells apart devices that share a USB ID
 * @param platform the system the mapping is for, because devices are numbered differently on each
 */
public record MappingKey(String guid, int crc, String platform) {

    /** @param bytes the SDL_GUID, laid out as in SDL_GetJoystickGUIDInfo */
    public static MappingKey of(byte[] bytes, String platform) {
        byte[] b = bytes.clone();
        int bus = word(b, 0), crc = 0;
        if (bus < ' ' || bus == 0xFF) {      // otherwise there's no checksum in it
            crc = word(b, 2);
            b[2] = b[3] = 0;
        }
        return new MappingKey(HexFormat.of().formatHex(b), crc, platform);
    }

    private static int word(byte[] b, int at) {
        return Byte.toUnsignedInt(b[at]) | Byte.toUnsignedInt(b[at + 1]) << 8;
    }

    /** Whether a line of a mapping file is a mapping for this kind of device on this system. */
    public boolean matches(String line) {
        String[] parts = line.strip().split(",");
        if (!parts[0].equalsIgnoreCase(guid)) return false;
        String lineCrc = field(parts, "crc:"), linePlatform = field(parts, "platform:");
        return linePlatform != null && linePlatform.equalsIgnoreCase(platform)
                && (lineCrc == null || lineCrc.equalsIgnoreCase(String.format("%04x", crc)));
    }

    private static String field(String[] parts, String name) {
        for (int i = 2; i < parts.length; i++) {
            if (parts[i].toLowerCase(Locale.ROOT).startsWith(name)) return parts[i].substring(name.length());
        }
        return null;
    }

    /** The controls and their inputs, as in the middle of a mapping: "a:b0,b:b1,". */
    public static String bindings(Map<MappingTarget, Binding> bindings) {
        StringBuilder s = new StringBuilder();
        for (MappingTarget t : MappingTarget.values()) {
            if (bindings.get(t) != null) s.append(t.field()).append(':').append(bindings.get(t).sdl()).append(',');
        }
        return s.toString();
    }

    /** The controls in a mapping that the wizard also asks for. */
    public static Map<MappingTarget, Binding> parse(String line) {
        Map<MappingTarget, Binding> bindings = new EnumMap<>(MappingTarget.class);
        for (String[] f : fields(line)) {
            Binding b = Binding.parse(f[1]);
            for (MappingTarget t : MappingTarget.values()) {
                if (t.field().equals(f[0]) && b != null) bindings.put(t, b);
            }
        }
        return bindings;
    }

    /**
     * What else a mapping has, such as paddles, a touchpad button or the kind of controller, so changing
     * it doesn't lose them. Leaves out anything whose input the new bindings use.
     */
    public static String extras(String line, Map<MappingTarget, Binding> bindings) {
        StringBuilder s = new StringBuilder();
        for (String[] f : fields(line)) {
            if (NOT_KEPT.contains(f[0])) continue;
            // "+leftx" and "-leftx" are halves of a stick, from buttons for example
            String control = f[0].replaceFirst("^[+-]", "");
            Binding b = Binding.parse(f[1]);
            boolean asked = Arrays.stream(MappingTarget.values()).anyMatch(t -> t.field().equals(control)
                    && (bindings.containsKey(t) || b != null && control.equals(f[0])));
            boolean used = b != null && bindings.values().stream().anyMatch(b::overlaps);
            if (!asked && !used) s.append(f[0]).append(':').append(f[1]).append(',');
        }
        return s.toString();
    }

    /** Written by {@link #line}, or only of use to other apps. */
    private static final Set<String> NOT_KEPT = Set.of("crc", "platform", "hint", "sdk>=", "sdk<=");

    private static List<String[]> fields(String line) {
        return Arrays.stream(line.split(",")).skip(2).map(f -> f.strip().split(":", 2)).filter(f -> f.length == 2).toList();
    }

    /**
     * A whole mapping, in the format of SDL and gamecontrollerdb.txt.
     *
     * @param extras     more fields, from {@link #extras}
     * @param byPosition adds a note SDL needs for GameCube controllers, whose mappings it otherwise takes
     *                   to go by the letters on the buttons, and rearranges
     */
    public String line(String name, Map<MappingTarget, Binding> bindings, String extras, boolean byPosition) {
        String clean = name.replaceAll("[,\\s\\p{Cntrl}]+", " ").strip();
        return guid + "," + (clean.isEmpty() ? "Controller" : clean) + "," + bindings(bindings) + extras
                + (byPosition ? "hint:!SDL_GAMECONTROLLER_USE_GAMECUBE_LABELS:=1," : "")
                + (crc != 0 ? String.format("crc:%04x,", crc) : "") + "platform:" + platform + ",";
    }
}
