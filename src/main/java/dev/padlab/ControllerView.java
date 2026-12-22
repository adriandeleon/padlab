package dev.padlab;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import static dev.padlab.GamepadState.*;

/** Draws a generic controller and lights up whatever is pressed. Colours match AtlantaFX Primer Dark. */
public final class ControllerView {

    public static final double W = 720, H = 420;

    private static final Color BODY = Color.web("#161b22");
    private static final Color BODY_EDGE = Color.web("#30363d");
    private static final Color IDLE = Color.web("#21262d");
    private static final Color EDGE = Color.web("#484f58");
    private static final Color TEXT = Color.web("#e6edf3");
    private static final Color MUTED = Color.web("#7d8590");
    private static final Color ACCENT = Color.web("#2f81f7");
    private static final Color WARN = Color.web("#d29922");
    private static final Color TRACE = Color.web("#3fb950");

    // Stick centres and radius; the circularity trace is drawn on the same scale
    private static final double LSX = 215, LSY = 170, RSX = 435, RSY = 295, STICK_R = 52;
    // Touchpad (PlayStation); on other controllers the same spot is just a button outline
    private static final double TPX = 300, TPY = 72, TPW = 120, TPH = 56;

    private final Canvas canvas = new Canvas(W, H);

    public Canvas node() {
        return canvas;
    }

    public void drawMessage(String title, String detail) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, W, H);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.setFill(TEXT);
        g.setFont(Font.font(null, FontWeight.BOLD, 20));
        g.fillText(title, W / 2, H / 2 - 14);
        g.setFill(MUTED);
        g.setFont(Font.font(14));
        g.fillText(detail, W / 2, H / 2 + 16);
    }

    /**
     * @param deadzone fraction of the stick's travel (0..1) treated as centred
     * @param peakL    highest left trigger value seen, 0..1
     * @param peakR    highest right trigger value seen, 0..1
     * @param traceL   circularity reach per direction for the left stick (see {@link CircularityTest#reach()}), or null
     * @param traceR   the same for the right stick, or null
     */
    public void draw(GamepadState s, double deadzone, double peakL, double peakR, double[] traceL, double[] traceR) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, W, H);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);

        // Body
        g.setFill(BODY);
        g.fillRoundRect(90, 60, 540, 320, 150, 150);
        g.setStroke(BODY_EDGE);
        g.setLineWidth(2);
        g.strokeRoundRect(90, 60, 540, 320, 150, 150);

        // Shoulders and triggers
        pill(g, 150, 28, 120, 24, s.pressed(LEFT_SHOULDER), s.isNintendo() ? "L" : s.isPlayStation() ? "L1" : "LB");
        pill(g, 450, 28, 120, 24, s.pressed(RIGHT_SHOULDER), s.isNintendo() ? "R" : s.isPlayStation() ? "R1" : "RB");
        trigger(g, 30, s.axis(LEFT_TRIGGER), peakL, s.isNintendo() ? "ZL" : s.isPlayStation() ? "L2" : "LT");
        trigger(g, W - 30 - 26, s.axis(RIGHT_TRIGGER), peakR, s.isNintendo() ? "ZR" : s.isPlayStation() ? "R2" : "RT");

        // Sticks
        stick(g, LSX, LSY, s.axis(LEFT_X), s.axis(LEFT_Y), s.pressed(LEFT_STICK), deadzone);
        stick(g, RSX, RSY, s.axis(RIGHT_X), s.axis(RIGHT_Y), s.pressed(RIGHT_STICK), deadzone);

        // D-pad
        double dx = 290, dy = 295, a = 24;
        pad(g, dx - a / 2, dy - a * 1.5, a, a, s.pressed(DPAD_UP), "▲");
        pad(g, dx - a / 2, dy + a * 0.5, a, a, s.pressed(DPAD_DOWN), "▼");
        pad(g, dx - a * 1.5, dy - a / 2, a, a, s.pressed(DPAD_LEFT), "◀");
        pad(g, dx + a * 0.5, dy - a / 2, a, a, s.pressed(DPAD_RIGHT), "▶");

        // Face buttons (SDL reports by position: south, east, west, north)
        String[] face = s.isPlayStation() ? new String[]{"✕", "○", "□", "△"}
                : s.isNintendo() ? new String[]{"B", "A", "Y", "X"}
                : new String[]{"A", "B", "X", "Y"};
        double fx = 515, fy = 170, f = 38;
        round(g, fx, fy + f, 19, s.pressed(SOUTH), face[0]);
        round(g, fx + f, fy, 19, s.pressed(EAST), face[1]);
        round(g, fx - f, fy, 19, s.pressed(WEST), face[2]);
        round(g, fx, fy - f, 19, s.pressed(NORTH), face[3]);

        // Centre cluster
        round(g, 310, 175, 12, s.pressed(BACK), "");
        round(g, 410, 175, 12, s.pressed(START), "");
        round(g, 360, 150, 18, s.pressed(GUIDE), "⌂");
        round(g, 360, 205, 9, s.pressed(MISC1), "");
        pad(g, TPX, TPY, TPW, TPH, s.pressed(TOUCHPAD), "");
        fingers(g, s.fingers());
        label(g, 310, 196, "back");
        label(g, 410, 196, "start");

        // Back paddles (Elite, Steam Deck style); only some controllers have them
        pad(g, 245, 352, 34, 16, s.pressed(LEFT_PADDLE1), "");
        pad(g, 285, 352, 34, 16, s.pressed(LEFT_PADDLE2), "");
        pad(g, 401, 352, 34, 16, s.pressed(RIGHT_PADDLE2), "");
        pad(g, 441, 352, 34, 16, s.pressed(RIGHT_PADDLE1), "");
        label(g, 360, 360, "paddles");

        // Circularity traces last, so nothing covers the parts that reach past the stick ring
        trace(g, LSX, LSY, traceL);
        trace(g, RSX, RSY, traceR);
    }

    // ------------------------------------------------------------------ shapes

    /** A dot per finger on the touchpad, larger with more pressure, numbered from 1. */
    private void fingers(GraphicsContext g, GamepadState.Finger[] fingers) {
        for (int i = 0; i < fingers.length; i++) {
            GamepadState.Finger f = fingers[i];
            if (!f.down()) continue;
            double x = TPX + Math.clamp(f.x(), 0, 1) * TPW;
            double y = TPY + Math.clamp(f.y(), 0, 1) * TPH;
            double r = 6 + 4 * Math.clamp(f.pressure(), 0, 1);
            g.setFill(WARN);
            g.fillOval(x - r, y - r, r * 2, r * 2);
            g.setFill(BODY);
            g.setFont(Font.font(null, FontWeight.BOLD, 10));
            g.fillText(String.valueOf(i + 1), x, y);
        }
    }

    /** Outline of the furthest reach in each direction; gaps where no reach was recorded yet. */
    private void trace(GraphicsContext g, double cx, double cy, double[] reach) {
        if (reach == null) return;
        int n = reach.length;
        g.setStroke(TRACE);
        g.setLineWidth(2);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            if (reach[i] > 0 && reach[j] > 0) {
                double a = CircularityTest.angle(i), b = CircularityTest.angle(j);
                g.strokeLine(cx + Math.cos(a) * reach[i] * STICK_R, cy + Math.sin(a) * reach[i] * STICK_R,
                        cx + Math.cos(b) * reach[j] * STICK_R, cy + Math.sin(b) * reach[j] * STICK_R);
            } else if (reach[i] > 0) {
                double a = CircularityTest.angle(i);
                g.setFill(TRACE);
                g.fillOval(cx + Math.cos(a) * reach[i] * STICK_R - 1.5, cy + Math.sin(a) * reach[i] * STICK_R - 1.5, 3, 3);
            }
        }
    }

    private void stick(GraphicsContext g, double cx, double cy, double x, double y,
                       boolean clicked, double deadzone) {
        double r = STICK_R;
        g.setFill(clicked ? ACCENT.deriveColor(0, 1, 1, 0.35) : IDLE);
        g.fillOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(EDGE);
        g.setLineWidth(2);
        g.strokeOval(cx - r, cy - r, r * 2, r * 2);

        // Dead-zone ring
        double dz = r * deadzone;
        g.setLineDashes(4, 4);
        g.setStroke(MUTED);
        g.setLineWidth(1);
        g.strokeOval(cx - dz, cy - dz, dz * 2, dz * 2);
        g.setLineDashes();

        // Crosshair
        g.setStroke(BODY_EDGE);
        g.strokeLine(cx - r, cy, cx + r, cy);
        g.strokeLine(cx, cy - r, cx, cy + r);

        // Position dot; amber while it is inside the dead zone but not centred (possible drift)
        double mag = Math.min(1, Math.hypot(x, y));
        double px = cx + x * r, py = cy + y * r;
        Color dot = mag > deadzone ? ACCENT : mag > 0.02 ? WARN : MUTED;
        g.setFill(dot);
        g.fillOval(px - 9, py - 9, 18, 18);
    }

    private void trigger(GraphicsContext g, double x, double value, double peak, String name) {
        double top = 70, h = 220, w = 26;
        g.setFill(IDLE);
        g.fillRoundRect(x, top, w, h, 8, 8);
        double fill = h * Math.clamp(value, 0, 1);
        g.setFill(ACCENT);
        g.fillRoundRect(x, top + h - fill, w, fill, 8, 8);
        g.setStroke(EDGE);
        g.setLineWidth(1.5);
        g.strokeRoundRect(x, top, w, h, 8, 8);
        // Peak marker
        double py = top + h - h * Math.clamp(peak, 0, 1);
        g.setStroke(WARN);
        g.setLineWidth(2);
        g.strokeLine(x - 4, py, x + w + 4, py);

        g.setFill(TEXT);
        g.setFont(Font.font(null, FontWeight.BOLD, 13));
        g.fillText(name, x + w / 2, top - 14);
        g.setFill(MUTED);
        g.setFont(Font.font(12));
        g.fillText(Math.round(value * 100) + "%", x + w / 2, top + h + 14);
    }

    private void round(GraphicsContext g, double cx, double cy, double r, boolean on, String text) {
        g.setFill(on ? ACCENT : IDLE);
        g.fillOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(on ? ACCENT.brighter() : EDGE);
        g.setLineWidth(1.5);
        g.strokeOval(cx - r, cy - r, r * 2, r * 2);
        if (!text.isEmpty()) {
            g.setFill(TEXT);
            g.setFont(Font.font(null, FontWeight.BOLD, r));
            g.fillText(text, cx, cy);
        }
    }

    private void pad(GraphicsContext g, double x, double y, double w, double h, boolean on, String text) {
        g.setFill(on ? ACCENT : IDLE);
        g.fillRoundRect(x, y, w, h, 6, 6);
        g.setStroke(on ? ACCENT.brighter() : EDGE);
        g.setLineWidth(1.5);
        g.strokeRoundRect(x, y, w, h, 6, 6);
        if (!text.isEmpty()) {
            g.setFill(TEXT);
            g.setFont(Font.font(11));
            g.fillText(text, x + w / 2, y + h / 2);
        }
    }

    private void pill(GraphicsContext g, double x, double y, double w, double h, boolean on, String text) {
        g.setFill(on ? ACCENT : IDLE);
        g.fillRoundRect(x, y, w, h, h, h);
        g.setStroke(on ? ACCENT.brighter() : EDGE);
        g.setLineWidth(1.5);
        g.strokeRoundRect(x, y, w, h, h, h);
        g.setFill(TEXT);
        g.setFont(Font.font(null, FontWeight.BOLD, 12));
        g.fillText(text, x + w / 2, y + h / 2);
    }

    private void label(GraphicsContext g, double x, double y, String text) {
        g.setFill(MUTED);
        g.setFont(Font.font(10));
        g.fillText(text, x, y);
    }
}
